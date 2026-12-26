package net.minecraft.network.protocol.game;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMaps;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SerializableSuggestionTypes;
import net.minecraft.network.codec.StreamCodec;

public final class ClientboundCommandsPacket {
    private static final byte MASK_TYPE = 3;
    private static final byte FLAG_EXECUTABLE = 4;
    private static final byte FLAG_REDIRECT = 8;
    private static final byte FLAG_CUSTOM_SUGGESTIONS = 16;
    private static final byte FLAG_RESTRICTED = 32;
    private static final byte TYPE_ROOT = 0;
    private static final byte TYPE_LITERAL = 1;
    private static final byte TYPE_ARGUMENT = 2;

    public static final StreamCodec<StreamCodec.IO, ClientboundCommandsPacket> STREAM_CODEC = StreamCodec.ofIO(
            ClientboundCommandsPacket::write,
            ClientboundCommandsPacket::read
    );

    private final int rootIndex;
    private final List<Entry> entries;

    public <S, T extends S> ClientboundCommandsPacket(RootCommandNode<T> root, NodeInspector<S> inspector) {
        Reference2IntMap<CommandNode<T>> nodeToId = enumerateNodes(root);
        this.entries = createEntries(nodeToId, inspector);
        this.rootIndex = nodeToId.getInt(root);
    }

    private ClientboundCommandsPacket(List<Entry> entries, int rootIndex) {
        this.entries = entries;
        this.rootIndex = rootIndex;
        validateEntries(this.entries);
    }

    private static void write(DataOutput out, ClientboundCommandsPacket packet) throws IOException {
        out.writeInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            entry.write(out);
        }
        out.writeInt(packet.rootIndex);
    }

    private static ClientboundCommandsPacket read(DataInput in) throws IOException {
        int size = in.readInt();
        if (size < 0 || size > 65536) {
            throw new IOException("Invalid command tree size: " + size);
        }
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(readNode(in));
        }
        int rootIndex = in.readInt();
        if (rootIndex < 0 || rootIndex >= size) {
            throw new IOException("Invalid command tree root index: " + rootIndex);
        }
        return new ClientboundCommandsPacket(entries, rootIndex);
    }

    private static void validateEntries(List<Entry> entries, BiPredicate<Entry, IntSet> validator) {
        IntSet elementsToCheck = new IntOpenHashSet(IntSets.fromTo(0, entries.size()));
        while (!elementsToCheck.isEmpty()) {
            boolean worked = elementsToCheck.removeIf(index -> validator.test(entries.get(index), elementsToCheck));
            if (!worked) {
                throw new IllegalStateException("Server sent an impossible command tree");
            }
        }
    }

    private static void validateEntries(List<Entry> entries) {
        validateEntries(entries, Entry::canBuild);
        validateEntries(entries, Entry::canResolve);
    }

    private static <S> Reference2IntMap<CommandNode<S>> enumerateNodes(RootCommandNode<S> root) {
        Reference2IntMap<CommandNode<S>> nodeToId = new Reference2IntOpenHashMap<>();
        Queue<CommandNode<S>> queue = new ArrayDeque<>();
        queue.add(root);

        CommandNode<S> node;
        while ((node = queue.poll()) != null) {
            if (!nodeToId.containsKey(node)) {
                int id = nodeToId.size();
                nodeToId.put(node, id);
                queue.addAll(node.getChildren());
                if (node.getRedirect() != null) {
                    queue.add(node.getRedirect());
                }
            }
        }
        return nodeToId;
    }

    private static <S, T extends S> List<Entry> createEntries(Reference2IntMap<CommandNode<T>> nodeToId, NodeInspector<S> inspector) {
        ObjectArrayList<Entry> result = new ObjectArrayList<>(nodeToId.size());
        result.size(nodeToId.size());
        for (Reference2IntMap.Entry<CommandNode<T>> entry : Reference2IntMaps.fastIterable(nodeToId)) {
            result.set(entry.getIntValue(), createEntry(entry.getKey(), inspector, nodeToId));
        }
        return result;
    }

    private static Entry readNode(DataInput in) throws IOException {
        byte flags = in.readByte();
        int childCount = in.readInt();
        if (childCount < 0 || childCount > 65536) {
            throw new IOException("Invalid command child count: " + childCount);
        }
        int[] children = new int[childCount];
        for (int i = 0; i < childCount; i++) {
            children[i] = in.readInt();
        }
        int redirect = (flags & FLAG_REDIRECT) != 0 ? in.readInt() : 0;
        NodeStub stub = readStub(in, flags);
        return new Entry(stub, flags, redirect, children);
    }

    @Nullable
    private static NodeStub readStub(DataInput in, byte flags) throws IOException {
        int type = flags & MASK_TYPE;
        if (type == TYPE_ARGUMENT) {
            String id = in.readUTF();
            SerializableArgument<?> arg = SerializableArgumentTypes.STREAM_CODEC.decode(StreamCodec.IO.reading(in));
            if ((flags & FLAG_CUSTOM_SUGGESTIONS) != 0) {
                SerializableCustomSuggestion suggestion = SerializableSuggestionTypes.STREAM_CODEC.decode(StreamCodec.IO.reading(in));
                return new ArgumentNodeStubWithSuggestion(id, arg, suggestion);
            }
            return new ArgumentNodeStubWithoutSuggestion(id, arg);
        }
        if (type == TYPE_LITERAL) {
            return new LiteralNodeStub(in.readUTF());
        }
        return null;
    }

    private static <S> Entry createEntry(CommandNode<S> node, NodeInspector<? super S> inspector, ToIntFunction<CommandNode<S>> ids) {
        int flags = 0;
        int redirect;
        if (node.getRedirect() != null) {
            flags |= FLAG_REDIRECT;
            redirect = ids.applyAsInt(node.getRedirect());
        } else {
            redirect = 0;
        }
        if (inspector.isExecutable(node)) {
            flags |= FLAG_EXECUTABLE;
        }
        if (inspector.isRestricted(node)) {
            flags |= FLAG_RESTRICTED;
        }

        NodeStub stub;
        switch (node) {
            case RootCommandNode<? extends S> _ -> {
                flags |= TYPE_ROOT;
                stub = null;
            }
            case ArgumentCommandNode<? extends S, ?> arg -> {
                String id = arg.getName();
                SerializableArgument<?> type = SerializableArgument.unwrapOrThrow(arg.getType());
                flags |= TYPE_ARGUMENT;
                SuggestionProvider<? extends S> customSuggestions = arg.getCustomSuggestions();
                if (customSuggestions != null) {
                    stub = new ArgumentNodeStubWithSuggestion(id, type, CustomSuggestion.unwrapOrThrow(customSuggestions).serializable());
                    flags |= FLAG_CUSTOM_SUGGESTIONS;
                } else {
                    stub = new ArgumentNodeStubWithoutSuggestion(id, type);
                }
            }
            case LiteralCommandNode<? extends S> literal -> {
                stub = new LiteralNodeStub(literal.getLiteral());
                flags |= TYPE_LITERAL;
            }
            default -> throw new UnsupportedOperationException("Unknown node type " + node);
        }

        int[] childrenIds = node.getChildren().stream().mapToInt(ids).toArray();
        return new Entry(stub, flags, redirect, childrenIds);
    }

    public <S> RootCommandNode<S> getRoot(NodeBuilder<S> builder) {
        return (RootCommandNode<S>) new NodeResolver<>(builder, this.entries).resolve(this.rootIndex);
    }

    public int nodeCount() {
        return this.entries.size();
    }

    private record Entry(@Nullable NodeStub stub, int flags, int redirect, int[] children) {
        void write(DataOutput out) throws IOException {
            out.writeByte(this.flags);
            out.writeInt(this.children.length);
            for (int child : this.children) {
                out.writeInt(child);
            }
            if ((this.flags & FLAG_REDIRECT) != 0) {
                out.writeInt(this.redirect);
            }
            if (this.stub != null) {
                this.stub.write(out);
            }
        }

        boolean canBuild(IntSet unbuiltNodes) {
            return (this.flags & FLAG_REDIRECT) == 0 || !unbuiltNodes.contains(this.redirect);
        }

        boolean canResolve(IntSet unresolvedNodes) {
            for (int child : this.children) {
                if (unresolvedNodes.contains(child)) {
                    return false;
                }
            }
            return true;
        }
    }

    private interface NodeStub {
        <S> ArgumentBuilder<S, ?> build(NodeBuilder<S> builder);

        void write(DataOutput out) throws IOException;
    }

    private record LiteralNodeStub(String id) implements NodeStub {
        @Override
        public <S> ArgumentBuilder<S, ?> build(NodeBuilder<S> builder) {
            return builder.createLiteral(this.id);
        }

        @Override
        public void write(DataOutput out) throws IOException {
            out.writeUTF(this.id);
        }
    }

    private record ArgumentNodeStubWithoutSuggestion(String id, SerializableArgument<?> argument) implements NodeStub {
        @Override
        public <S> ArgumentBuilder<S, ?> build(NodeBuilder<S> builder) {
            return builder.createArgument(this.id, this.argument.toBrigadier(), null);
        }

        @Override
        public void write(DataOutput out) throws IOException {
            out.writeUTF(this.id);
            SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(out), this.argument);
        }
    }

    private record ArgumentNodeStubWithSuggestion(
            String id,
            SerializableArgument<?> argument,
            SerializableCustomSuggestion customSuggestion
    ) implements NodeStub {
        @Override
        public <S> ArgumentBuilder<S, ?> build(NodeBuilder<S> builder) {
            return builder.createArgument(this.id, this.argument.toBrigadier(), this.customSuggestion);
        }

        @Override
        public void write(DataOutput out) throws IOException {
            out.writeUTF(this.id);
            SerializableArgumentTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(out), this.argument);
            SerializableSuggestionTypes.STREAM_CODEC.encode(StreamCodec.IO.writing(out), this.customSuggestion);
        }
    }

    public interface NodeBuilder<S> {
        ArgumentBuilder<S, ?> createLiteral(String id);

        ArgumentBuilder<S, ?> createArgument(String id, ArgumentType<?> argumentType, @Nullable CustomSuggestion customSuggestion);

        ArgumentBuilder<S, ?> configure(ArgumentBuilder<S, ?> input, boolean executable, boolean restricted);
    }

    public interface NodeInspector<S> {
        boolean isExecutable(CommandNode<? extends S> node);

        boolean isRestricted(CommandNode<? extends S> node);
    }

    private static final class NodeResolver<S> {
        private final NodeBuilder<S> builder;
        private final List<Entry> entries;
        private final List<CommandNode<S>> nodes;

        private NodeResolver(NodeBuilder<S> builder, List<Entry> entries) {
            this.builder = builder;
            this.entries = entries;
            ObjectArrayList<CommandNode<S>> nodes = new ObjectArrayList<>();
            nodes.size(entries.size());
            this.nodes = nodes;
        }

        public CommandNode<S> resolve(int index) {
            CommandNode<S> currentNode = this.nodes.get(index);
            if (currentNode != null) {
                return currentNode;
            }

            Entry entry = this.entries.get(index);
            CommandNode<S> result;
            if (entry.stub == null) {
                result = new RootCommandNode<>();
            } else {
                ArgumentBuilder<S, ?> resultBuilder = entry.stub.build(this.builder);
                if ((entry.flags & FLAG_REDIRECT) != 0) {
                    resultBuilder.redirect(this.resolve(entry.redirect));
                }
                boolean isExecutable = (entry.flags & FLAG_EXECUTABLE) != 0;
                boolean isRestricted = (entry.flags & FLAG_RESTRICTED) != 0;
                result = this.builder.configure(resultBuilder, isExecutable, isRestricted).build();
            }

            this.nodes.set(index, result);
            for (int childId : entry.children) {
                CommandNode<S> child = this.resolve(childId);
                if (!(child instanceof RootCommandNode)) {
                    result.addChild(child);
                }
            }
            return result;
        }
    }
}

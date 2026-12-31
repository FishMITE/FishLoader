package net.minecraft.advancements.predicates;

import com.mojang.serialization.Codec;
import net.minecraft.Entity;
import net.minecraft.ItemStack;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;
import net.minecraft.TileEntity;

/** SNBT predicate matching compounds on items, entities, and block entities. */
public record NbtPredicate(String tag) {
    public static final Codec<NbtPredicate> CODEC = Codec.STRING.xmap(NbtPredicate::new, NbtPredicate::tag);

    public boolean matches(ItemStack stack) {
        return stack != null && Runtime.matchesItem(tag, stack);
    }

    public boolean matches(Entity entity) {
        return entity != null && Runtime.matchesEntity(tag, entity);
    }

    public boolean matches(TileEntity tile) {
        return tile != null && Runtime.matchesTile(tag, tile);
    }

    public boolean matches(NBTTagCompound actual) {
        return Runtime.matchesCompound(tag, actual);
    }

    public static NBTTagCompound parseCompound(String snbt) {
        return Runtime.parseCompound(snbt);
    }

    public static boolean compareNbt(NBTBase expected, NBTBase actual, boolean partialList) {
        return Runtime.compareNbt(expected, actual, partialList);
    }

    private static final class Runtime {
        static boolean matchesItem(String tag, ItemStack stack) {
            return matchesCompound(tag, stack.stackTagCompound);
        }

        static boolean matchesEntity(String tag, Entity entity) {
            var nbt = new NBTTagCompound();
            entity.writeToNBT(nbt);
            return matchesCompound(tag, nbt);
        }

        static boolean matchesTile(String tag, TileEntity tile) {
            var nbt = new NBTTagCompound();
            tile.writeToNBT(nbt);
            return matchesCompound(tag, nbt);
        }

        static boolean matchesCompound(String tag, NBTTagCompound actual) {
            var expected = parseCompound(tag);
            return expected != null && compareNbt(expected, actual, true);
        }

        static NBTTagCompound parseCompound(String snbt) {
            if (snbt == null) return null;
            var s = snbt.trim();
            if (s.isEmpty()) return new NBTTagCompound();
            return new SnbtParser(s).parseCompound();
        }

        static boolean compareNbt(NBTBase expected, NBTBase actual, boolean partialList) {
            if (expected == null) return true;
            if (actual == null) return false;
            if (expected instanceof NBTTagCompound expC && actual instanceof NBTTagCompound actC) {
                for (Object entry : expC.getTags()) {
                    var expChild = (NBTBase) entry;
                    var name = expChild.getName();
                    if (!actC.hasKey(name)) return false;
                    if (!compareNbt(expChild, actC.getTag(name), partialList)) return false;
                }
                return true;
            }
            if (expected instanceof NBTTagList expL && actual instanceof NBTTagList actL) {
                if (expL.tagCount() == 0) return true;
                if (partialList) {
                    for (int i = 0; i < expL.tagCount(); i++) {
                        var target = expL.tagAt(i);
                        boolean found = false;
                        for (int j = 0; j < actL.tagCount(); j++) {
                            if (compareNbt(target, actL.tagAt(j), true)) { found = true; break; }
                        }
                        if (!found) return false;
                    }
                    return true;
                }
                if (expL.tagCount() != actL.tagCount()) return false;
                for (int i = 0; i < expL.tagCount(); i++) {
                    if (!compareNbt(expL.tagAt(i), actL.tagAt(i), false)) return false;
                }
                return true;
            }
            return expected.equals(actual);
        }

        private static final class SnbtParser {
            private final String s;
            private int pos;
            SnbtParser(String s) { this.s = s; }

            private void skipWs() { while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++; }
            private char peek() { return pos < s.length() ? s.charAt(pos) : 0; }
            private void expect(char c) {
                skipWs();
                if (peek() != c) throw new IllegalArgumentException("Expected '" + c + "' at " + pos + " in SNBT: " + s);
                pos++;
            }

            NBTTagCompound parseCompound() {
                var compound = new NBTTagCompound();
                expect('{');
                skipWs();
                while (peek() != '}' && pos < s.length()) {
                    String key = parseStringOrUnquoted();
                    expect(':');
                    NBTBase val = parseValue(key);
                    compound.setTag(key, val);
                    skipWs();
                    if (peek() == ',') { pos++; skipWs(); }
                    else break;
                }
                expect('}');
                return compound;
            }

            private NBTBase parseValue(String name) {
                skipWs();
                char c = peek();
                if (c == '{') { var tag = parseCompound(); tag.setName(name); return tag; }
                if (c == '[') {
                    var list = new NBTTagList(name);
                    pos++;
                    skipWs();
                    while (peek() != ']' && pos < s.length()) {
                        list.appendTag(parseValue(""));
                        skipWs();
                        if (peek() == ',') { pos++; skipWs(); }
                        else break;
                    }
                    expect(']');
                    return list;
                }
                if (c == '"' || c == '\'') return new NBTTagString(name, parseQuoted());
                String token = parseUnquoted();
                if (token.equalsIgnoreCase("true")) return new NBTTagByte(name, (byte) 1);
                if (token.equalsIgnoreCase("false")) return new NBTTagByte(name, (byte) 0);
                if (token.length() > 1) {
                    char last = Character.toLowerCase(token.charAt(token.length() - 1));
                    String num = token.substring(0, token.length() - 1);
                    try {
                        switch (last) {
                            case 'b' -> { return new NBTTagByte(name, Byte.parseByte(num)); }
                            case 's' -> { return new NBTTagShort(name, Short.parseShort(num)); }
                            case 'l' -> { return new NBTTagLong(name, Long.parseLong(num)); }
                            case 'f' -> { return new NBTTagFloat(name, Float.parseFloat(num)); }
                            case 'd' -> { return new NBTTagDouble(name, Double.parseDouble(num)); }
                        }
                    } catch (NumberFormatException ignored) {}
                }
                try { return new NBTTagInt(name, Integer.parseInt(token)); } catch (NumberFormatException ignored) {}
                try { return new NBTTagDouble(name, Double.parseDouble(token)); } catch (NumberFormatException ignored) {}
                return new NBTTagString(name, token);
            }

            private String parseStringOrUnquoted() {
                skipWs();
                return (peek() == '"' || peek() == '\'') ? parseQuoted() : parseUnquoted();
            }

            private String parseQuoted() {
                char quote = s.charAt(pos++);
                var sb = new StringBuilder();
                while (pos < s.length()) {
                    char c = s.charAt(pos++);
                    if (c == '\\' && pos < s.length()) sb.append(s.charAt(pos++));
                    else if (c == quote) return sb.toString();
                    else sb.append(c);
                }
                throw new IllegalArgumentException("Unterminated string in SNBT: " + s);
            }

            private String parseUnquoted() {
                int start = pos;
                while (pos < s.length()) {
                    char c = s.charAt(pos);
                    if (Character.isWhitespace(c) || c == ':' || c == ',' || c == '}' || c == ']' || c == '{' || c == '[') break;
                    pos++;
                }
                if (pos == start) throw new IllegalArgumentException("Unexpected char at " + pos + " in SNBT: " + s);
                return s.substring(start, pos);
            }
        }
    }
}

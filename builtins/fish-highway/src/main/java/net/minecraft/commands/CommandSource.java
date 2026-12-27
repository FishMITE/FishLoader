package net.minecraft.commands;

import net.minecraft.ChatMessageComponent;
import net.minecraft.ICommandSender;

public interface CommandSource {
    CommandSource NULL = new CommandSource() {
        @Override
        public void sendSystemMessage(ChatMessageComponent message) {}

        @Override
        public boolean acceptsSuccess() {
            return false;
        }

        @Override
        public boolean acceptsFailure() {
            return false;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    };

    void sendSystemMessage(ChatMessageComponent message);

    boolean acceptsSuccess();

    boolean acceptsFailure();

    boolean shouldInformAdmins();

    static CommandSource fromSender(ICommandSender sender) {
        if (sender == null) return NULL;
        return new CommandSource() {
            @Override
            public void sendSystemMessage(ChatMessageComponent message) {
                sender.sendChatToPlayer(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return true;
            }
        };
    }
}

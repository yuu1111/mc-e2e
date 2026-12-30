package dev.mce2e.game.server.v1_15_2;

class CommandOutputMethods {
    private void sendSystemMessage(Component message) {
        output.add(message.getString());
        for (Component part : message.getSiblings()) {
            HoverEvent hover = part.getStyle().getHoverEvent();
            if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_TEXT) {
                output.add(hover.getValue().getString());
            }
        }
    }

    @Override
    public void sendMessage(Component message);
}

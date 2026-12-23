package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.spud114.shifter.CommandCatalog.Action;
import org.spud114.shifter.CommandCatalog.Category;

record HelpCommand(Shifter plugin) {
    boolean show(CommandSender sender, String[] args) {
        if (args.length > 1) {
            Category topic = Category.find(args[1]);
            if (topic == null || !topic.allows(sender)) {
                sender.sendMessage("§cUnknown help topic. Use /shift help.");
                return true;
            }
            return category(sender, topic);
        }
        sender.sendMessage("§5§lShifter §7— §f/shift help [category]");
        if (sender instanceof Player) {
            sender.sendMessage("§6Transformation");
            summary(sender, Category.SHIFT);
            summary(sender, Category.UNSHIFT);
        }
        if (sender.isOp()) {
            sender.sendMessage("§6Administration §7— Arc " + currentArc());
            for (Category category : Category.values()) {
                if (category != Category.HELP && category != Category.SHIFT
                        && category != Category.UNSHIFT && category.allows(sender)) {
                    summary(sender, category);
                }
            }
        }
        return true;
    }

    private int currentArc() {
        return plugin == null ? 1 : plugin.getStoryArcManager().getCurrentArc();
    }

    private void summary(CommandSender sender, Category topic) {
        sender.sendMessage("§e/shift " + topic.key() + " §7— " + topic.description);
    }

    boolean category(CommandSender sender, Category topic) {
        summary(sender, topic);
        int arc = currentArc();
        for (Action action : CommandCatalog.ACTIONS) {
            if (action.category() == topic && action.visible(sender, arc)) {
                sender.sendMessage("§e" + action.usage());
            }
        }
        if (topic == Category.ITEM) {
            sender.sendMessage("§7Relics — " + String.join(", ", CommandCatalog.RELICS));
        }
        return true;
    }
}

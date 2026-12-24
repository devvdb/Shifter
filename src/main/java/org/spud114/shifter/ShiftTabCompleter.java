package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.spud114.shifter.CommandCatalog.Action;
import org.spud114.shifter.CommandCatalog.Category;

import java.util.ArrayList;
import java.util.List;

public final class ShiftTabCompleter implements TabCompleter {
    private final Shifter plugin;

    public ShiftTabCompleter() {
        this(null);
    }

    public ShiftTabCompleter(Shifter plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) return List.of();
        String typed = args[args.length - 1];
        List<String> suggestions = new ArrayList<>();
        Category root = Category.find(args[0]);
        if (args.length == 1 || (args.length == 2 && root == Category.HELP)) {
            for (Category category : Category.values()) {
                if (category.allows(sender)) suggestions.add(category.key());
            }
        } else if (root != null && root.allows(sender) && sender.isOp()) {
            int arc = plugin == null ? 1 : plugin.getStoryArcManager().getCurrentArc();
            if (args.length == 2) {
                for (Action action : CommandCatalog.ACTIONS) {
                    if ((root == action.category() || root == action.alias()) && action.visible(sender, arc)) {
                        suggestions.add(action.name());
                    }
                }
                if (root == Category.STORY) suggestions.addAll(List.of("1", "2", "3"));
            } else {
                if (root == Category.SCENE && plugin != null && plugin.getCinematicCameraPrototype() != null) {
                    var director = plugin.getCinematicCameraPrototype().director();
                    var extra = director == null ? List.<String>of() : director.complete(args);
                    if (!extra.isEmpty()) return extra.stream()
                        .filter(s -> s.regionMatches(true, 0, typed, 0, typed.length())).toList();
                }
                Action action = CommandCatalog.resolve(root, args[1]);
                if (action != null && action.visible(sender, arc)) {
                    suggestions.addAll(arguments(action, args.length - 3));
                }
            }
        }
        return suggestions.stream().filter(s -> s.regionMatches(true, 0, typed, 0, typed.length())).toList();
    }

    private List<String> arguments(Action action, int index) {
        String[] arguments = action.arguments().split(" ");
        if (index >= arguments.length) return List.of();
        String token = arguments[index];
        return switch (token) {
            case "<type>" -> CommandCatalog.RELICS;
            case "<player>" -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            default -> token.contains("|")
                    ? List.of(token.substring(1, token.length() - 1).split("[|]")) : List.of();
        };
    }
}

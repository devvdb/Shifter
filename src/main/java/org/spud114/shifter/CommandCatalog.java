package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class CommandCatalog {
    enum Category {
        HELP("Show commands"),
        SHIFT("Transform into the Shifter"),
        UNSHIFT("End your transformation"),
        ROLE("Manage story roles"),
        ITEM("Give items and relics"),
        STORY("View or change the arc and manage story progress"),
        BOSS("Spawn and test encounters"),
        SETUP("Configure arenas and destinations"),
        SCENE("Control cinematics and dimensions"),
        DEBUG("Inspect and test Walker combat");

        final String description;

        Category(String description) {
            this.description = description;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        boolean allows(CommandSender sender) {
            return switch (this) {
                case HELP -> true;
                case SHIFT, UNSHIFT -> sender instanceof Player;
                case ROLE, ITEM, STORY -> sender.isOp();
                default -> sender.isOp() && sender instanceof Player;
            };
        }

        static Category find(String name) {
            String key = name.toLowerCase(Locale.ROOT);
            for (Category category : values()) {
                if (category.key().equals(key)) return category;
            }
            return null;
        }
    }

    record Action(Category category, String name, String arguments, boolean arcOne, Category alias) {
        boolean allows(CommandSender sender) {
            return category.allows(sender) && (alias == null || alias.allows(sender));
        }

        boolean visible(CommandSender sender, int arc) {
            return (!arcOne || arc == 1) && allows(sender);
        }

        String usage() {
            return "/shift " + category.key() + " " + name + (arguments.isEmpty() ? "" : " " + arguments);
        }
    }

    static final List<String> RELICS = List.of("heartforge", "gale", "voidwing", "gravetide",
            "ashenstep", "wardensbell", "frostbound", "echoshard");
    static final List<Action> ACTIONS = actions();

    private static List<Action> actions() {
        List<Action> actions = new ArrayList<>();
        add(actions, Category.ROLE, null, false, "list", "technician <player>", "remove <player>");
        add(actions, Category.ROLE, null, true, "matrix <player>", "sniper <player>");
        add(actions, Category.ITEM, null, false, "magnet <player>", "sniper <player>",
                "relic <type> <player>", "weapon <type> <player>");
        add(actions, Category.ITEM, null, true, "matrix <player>", "compass <1|2|3|4|5|6> <player>");
        add(actions, Category.STORY, null, false, "arc <1|2|3>");
        add(actions, Category.STORY, Category.DEBUG, true, "resetmatrix", "resetroles", "resetstory");
        add(actions, Category.BOSS, Category.DEBUG, false, "drifterspawn", "drifter4spawn",
                "drifterremove", "drifterremoveall", "drifterfight", "drifterstun", "drifterpin",
                "drifterkill", "wavestart", "crawlerboss", "crawlerclear", "lavaboss", "lavakill",
                "dividerboss", "dividerkill");
        add(actions, Category.BOSS, Category.DEBUG, true, "herobrinekill", "codepapers",
                "puzzlestart", "boss2complete");
        add(actions, Category.SETUP, Category.ITEM, false, "setcrawlerlair", "setcrawlerwall",
                "setcrawlerspawner <1|2|3|4>", "setcrawlerchamber", "setlavapit <1|2|3>",
                "setnethergatewall", "setnetherkeywall", "setnetherbossdest",
                "setnetherbossdropwall", "setnetherbossarena");
        add(actions, Category.SETUP, Category.ITEM, true, "setspawn <1|2>", "setcodewall",
                "setbossdropwall", "setshrine", "setmatrix <1|2>", "setcompass <1|2|3|4>");
        add(actions, Category.SCENE, Category.DEBUG, false, "dunes");
        add(actions, Category.SCENE, null, false, "ecine <status|play|state|stop>", "camera <play|rehearse|preview|list|hide|stop|state|pause|resume|seek>");

        add(actions, Category.SCENE, null, false, "directorhelp", "create <id>", "edit <id>",
                "point <add|cut|list|remove|update|time|swap>", "event <add|list|remove>",
                "exitpoint <set|clear|show>", "chain <id>", "duration <seconds>", "rename <id>",
                "duplicate <id>", "delete <id>", "live <create|edit|cue|start|rehearse|state|stop|list>",
                "region <pos1|pos2|arm|disarm|reset|list|remove>", "approve <set|remove|list>");
        add(actions, Category.SCENE, Category.DEBUG, true, "intro");
        add(actions, Category.DEBUG, null, false, "status", "leg <1|2|3>", "phase2", "pound",
                "core <health>", "corekill", "defeat", "hitboxes");
        return List.copyOf(actions);
    }

    private static void add(List<Action> actions, Category category, Category alias,
                            boolean arcOne, String... patterns) {
        for (String pattern : patterns) {
            String[] parts = pattern.split(" ", 2);
            actions.add(new Action(category, parts[0], parts.length == 2 ? parts[1] : "", arcOne, alias));
        }
    }

    // Arc filtering is for discovery only. Exact legacy commands continue to work in every arc.
    static Action resolve(Category root, String name) {
        if (root == null) return null;
        String key = name.toLowerCase(Locale.ROOT);
        for (Action action : ACTIONS) {
            if ((action.category() == root || action.alias() == root)
                    && action.name().equals(key)) return action;
        }
        return null;
    }
}

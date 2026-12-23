package org.spud114.shifter;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.spud114.shifter.CommandCatalog.Action;
import org.spud114.shifter.CommandCatalog.Category;
import org.spud114.shifter.story.ShifterStoryManager;

public final class ShiftCommand implements CommandExecutor {
    private final HelpCommand help;
    private final TransformationCommand transformation;
    private final BossCommand boss;
    private final SetupCommand setup;
    private final ItemCommand item;
    private final RoleCommand role;
    private final StoryCommand story;
    private final SceneCommand scene;
    private final DebugCommand debug;

    public ShiftCommand(Shifter plugin, ShiftManager shiftManager, ShifterStoryManager storyManager) {
        help = new HelpCommand(plugin);
        transformation = new TransformationCommand(shiftManager);
        boss = new BossCommand(plugin);
        setup = new SetupCommand(plugin);
        item = new ItemCommand(plugin);
        role = new RoleCommand(plugin, storyManager);
        story = new StoryCommand(plugin, storyManager);
        scene = new SceneCommand(plugin);
        debug = new DebugCommand(shiftManager);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Category root = args.length == 0 ? Category.HELP : Category.find(args[0]);
        if (root == null) {
            sender.sendMessage("§cUnknown Shifter command. Use /shift help.");
            return true;
        }
        if (!root.allows(sender)) return denied(sender);
        if (root == Category.HELP) return help.show(sender, args);
        if (root == Category.SHIFT || root == Category.UNSHIFT) return transformation.execute((Player) sender, args);
        if (args.length == 1) {
            if (root == Category.STORY) return story.execute(sender, args);
            return help.category(sender, root);
        }

        Action action = CommandCatalog.resolve(root, args[1]);
        if (action == null) {
            if (root == Category.STORY && args[1].matches("[+-]?[0-9]+")) {
                return story.execute(sender, args);
            }
            sender.sendMessage("§cUnknown action. Use /shift help " + root.key());
            return true;
        }
        if (!action.allows(sender)) return denied(sender);

        return switch (action.category()) {
            case BOSS -> boss.execute((Player) sender, action, args);
            case SETUP -> setup.execute((Player) sender, action, args);
            case ITEM -> item.execute(sender, args);
            case ROLE -> role.execute(sender, args);
            case STORY -> story.execute(sender, args);
            case SCENE -> scene.execute((Player) sender, args);
            case DEBUG -> debug.execute((Player) sender, args);
            default -> throw new IllegalStateException("Unexpected action " + action.name());
        };
    }

    private boolean denied(CommandSender sender) {
        sender.sendMessage(sender instanceof Player
                ? "§cOnly operators can use this command."
                : "§cThis command requires an in-game player or operator privileges.");
        return true;
    }
}

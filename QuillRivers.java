package dev.quillrivers;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class QuillRivers implements ModInitializer {
    private static final String WAND_NAME = "River Quill";
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static int ticks;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !holdingWand(player)) return InteractionResult.PASS;
            if (!level.isClientSide() && player instanceof ServerPlayer sp && allowed(sp)) {
                if (sp.isShiftKeyDown()) menu(sp);
                else addPoint(sp, hit.getBlockPos());
            }
            return InteractionResult.SUCCESS;
        });

        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (!holdingWand(player)) return InteractionResult.PASS;
            if (!level.isClientSide() && player instanceof ServerPlayer sp && allowed(sp)) {
                Session s = session(sp);
                if (!s.points.isEmpty()) s.points.remove(s.points.size() - 1);
                say(sp, "Removed last point. " + s.points.size() + " left.");
            }
            return InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(QuillRivers::preview);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(command()));
    }

    private static boolean holdingWand(Player player) {
        ItemStack stack = player.getMainHandItem();
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return stack.is(Items.STICK) && name != null && name.getString().equals(WAND_NAME);
    }

    private static boolean allowed(ServerPlayer player) {
        boolean ok = player.isCreative() && Commands.LEVEL_GAMEMASTERS.check(player.permissions());
        if (!ok) say(player, "You need creative mode and operator rights (or cheats on).");
        return ok;
    }

    private static Session session(ServerPlayer player) {
        return SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    private static void addPoint(ServerPlayer player, BlockPos pos) {
        Session s = session(player);
        ServerLevel level = (ServerLevel) player.level();
        if (s.dimension != level.dimension()) {
            s.points.clear();
            s.dimension = level.dimension();
        }
        if (s.points.size() >= 64) {
            say(player, "64 points is the limit.");
            return;
        }
        s.points.add(pos.immutable());
        say(player, "Point " + s.points.size() + " set. Sneak + right-click for the menu.");
    }

    private static MutableComponent button(String label, String command) {
        return Component.literal("[" + label + "] ").withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.RunCommand(command)));
    }

    private static void menu(ServerPlayer player) {
        Session s = session(player);
        say(player, "Quill Rivers: " + (s.lake ? "lake" : "river") + ", " + s.style.name().toLowerCase()
                + ", width " + s.width + ", depth " + s.depth + ", plants " + (s.plants ? "on" : "off")
                + ", trees " + (s.clearTrees ? "removed" : "kept"));
        player.sendSystemMessage(button("Build", "/quill build").append(button("Undo", "/quill undo"))
                .append(button("Clear points", "/quill clear")).append(button("Shuffle", "/quill shuffle")));
        player.sendSystemMessage(button("River", "/quill river").append(button("Lake", "/quill lake"))
                .append(button("Plants", "/quill plants")).append(button("Trees", "/quill trees")));
        MutableComponent looks = Component.literal("Look: ");
        for (Style style : Style.values()) {
            String n = style.name().toLowerCase();
            looks.append(button(n, "/quill style " + n));
        }
        player.sendSystemMessage(looks);
        player.sendSystemMessage(button("Narrower", "/quill width " + Math.max(3, s.width - 2))
                .append(button("Wider", "/quill width " + Math.min(31, s.width + 2)))
                .append(button("Shallower", "/quill depth " + Math.max(1, s.depth - 1)))
                .append(button("Deeper", "/quill depth " + Math.min(10, s.depth + 1))));
    }

    private interface Action {
        void run(ServerPlayer player, Session session);
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!allowed(player)) return 0;
        action.run(player, session(player));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> sub(String name, Action action) {
        return Commands.literal(name).executes(ctx -> run(ctx, action));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setting(String name, Consumer<Session> change) {
        return sub(name, (player, s) -> {
            change.accept(s);
            menu(player);
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        LiteralArgumentBuilder<CommandSourceStack> style = Commands.literal("style");
        for (Style look : Style.values()) {
            style.then(setting(look.name().toLowerCase(), s -> s.style = look));
        }

        return Commands.literal("quill")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> run(ctx, (player, s) -> {
                    ItemStack wand = new ItemStack(Items.STICK);
                    wand.set(DataComponents.CUSTOM_NAME, Component.literal(WAND_NAME));
                    player.getInventory().add(wand);
                    say(player, "Right-click: add point. Left-click: remove last point. Sneak + right-click: menu.");
                }))
                .then(sub("build", (player, s) -> {
                    ServerLevel level = (ServerLevel) player.level();
                    if (!s.points.isEmpty() && s.dimension != level.dimension()) {
                        say(player, "Your points are in another dimension.");
                        return;
                    }
                    say(player, Builder.build(level, s));
                }))
                .then(sub("undo", (player, s) -> {
                    Session.Snapshot last = s.undo.peek();
                    ServerLevel level = (ServerLevel) player.level();
                    if (last == null) {
                        say(player, "Nothing to undo.");
                    } else if (last.dimension() != level.dimension()) {
                        say(player, "Go back to the dimension you built in first.");
                    } else {
                        Builder.restore(level, s.undo.pop());
                        say(player, "Undone.");
                    }
                }))
                .then(sub("clear", (player, s) -> {
                    s.points.clear();
                    say(player, "Points cleared.");
                }))
                .then(setting("river", s -> s.lake = false))
                .then(setting("lake", s -> s.lake = true))
                .then(setting("plants", s -> s.plants = !s.plants))
                .then(setting("trees", s -> s.clearTrees = !s.clearTrees))
                .then(setting("shuffle", s -> s.seed++))
                .then(style)
                .then(Commands.literal("width").then(Commands.argument("blocks", IntegerArgumentType.integer(3, 31))
                        .executes(ctx -> run(ctx, (player, s) -> {
                            s.width = IntegerArgumentType.getInteger(ctx, "blocks");
                            menu(player);
                        }))))
                .then(Commands.literal("depth").then(Commands.argument("blocks", IntegerArgumentType.integer(1, 10))
                        .executes(ctx -> run(ctx, (player, s) -> {
                            s.depth = IntegerArgumentType.getInteger(ctx, "blocks");
                            menu(player);
                        }))));
    }

    /** Blue particles show the path before anything is built. Only the drawer sees them. */
    private static void preview(MinecraftServer server) {
        if (++ticks % 10 != 0) return;
        DustParticleOptions dust = new DustParticleOptions(0x2F8CFF, 1.5f);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Session s = SESSIONS.get(player.getUUID());
            ServerLevel level = (ServerLevel) player.level();
            if (s == null || s.points.isEmpty() || !holdingWand(player) || s.dimension != level.dimension()) continue;

            for (BlockPos p : s.points) {
                particle(level, player, dust, p.getX() + 0.5, p.getY() + 2, p.getZ() + 0.5);
            }
            if (s.points.size() < 2) continue;
            List<Shape.Point> line = s.lake ? Shape.curve(closed(s.points)) : Shape.curve(s.points);
            int step = Math.max(2, line.size() / 200);
            for (int i = 0; i < line.size(); i += step) {
                Shape.Point p = line.get(i);
                double y = s.points.get(0).getY() + 1.5;
                particle(level, player, dust, p.x(), y, p.z());
            }
        }
    }

    private static List<BlockPos> closed(List<BlockPos> points) {
        java.util.ArrayList<BlockPos> out = new java.util.ArrayList<>(points);
        out.add(points.get(0));
        return out;
    }

    private static void particle(ServerLevel level, ServerPlayer player, DustParticleOptions dust,
            double x, double y, double z) {
        level.sendParticles(player, dust, true, true, x, y, z, 1, 0, 0, 0, 0);
    }
}

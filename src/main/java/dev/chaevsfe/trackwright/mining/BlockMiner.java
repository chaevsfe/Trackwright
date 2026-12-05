package dev.chaevsfe.trackwright.mining;

import com.zurrtum.create.AllBlockTags;
import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.content.trains.track.FakeTrackBlock;
import com.zurrtum.create.content.trains.track.ITrackBlock;
import dev.chaevsfe.trackwright.Trackwright;
import dev.chaevsfe.trackwright.actors.TrainActors;
import dev.chaevsfe.trackwright.markers.Markers;
import dev.chaevsfe.trackwright.track.Messages;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public final class BlockMiner {
    public static final TagKey<Block> IMMUNE = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Trackwright.MOD_ID, "bore_immune"));
    public static final TagKey<Item> TOOLS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Trackwright.MOD_ID, "bore_tools"));

    private static final double DROP_REACH = 1.5;

    public enum Refusal {
        NOT_LOADED(Messages.BORE_NOT_LOADED),
        UNBREAKABLE(Messages.BORE_UNBREAKABLE),
        BLOCK_ENTITY(Messages.BORE_BLOCK_ENTITY),
        IMMUNE(Messages.BORE_IMMUNE),
        MARKED(Messages.BORE_MARKED),
        TOO_HARD(Messages.BORE_TOO_HARD),
        WRONG_TOOL(Messages.BORE_WRONG_TOOL),
        TOOL_WORN(Messages.BORE_TOOL_WORN),
        PROTECTED(Messages.BORE_PROTECTED),
        LAVA(Messages.BORE_LAVA),
        WATER(Messages.BORE_WATER),
        FALLING(Messages.BORE_FALLING),
        SYMMETRY(Messages.BORE_SYMMETRY);

        private final String message;

        Refusal(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }

    public record Problem(Refusal refusal, BlockPos pos, BlockState state) {
    }

    public record Rules(boolean lavaCheck, double maxHardness, boolean waterCheck, boolean iceMelts) {
    }

    public record Outcome(int mined, @Nullable BlockPos stoppedAt, List<ItemStack> collected) {
    }

    private BlockMiner() {
    }

    public static boolean isTool(ItemStack stack) {
        return !stack.isEmpty() && stack.is(TOOLS);
    }

    public static boolean needsMining(BlockState state) {
        return !state.canBeReplaced();
    }

    public static boolean kept(Level level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof ITrackBlock || state.getBlock() instanceof FakeTrackBlock || state.hasBlockEntity()
            || state.getDestroySpeed(level, pos) < 0 || state.is(IMMUNE) || state.is(AllBlockTags.NON_BREAKABLE)
            || TrainActors.isTrackEquipment(level, pos, state) || Markers.isProtected(level, pos);
    }

    public static boolean symmetryWandInHotbar(Player player) {
        return symmetryWandInHotbar(player, false);
    }

    public static boolean symmetryWandInHotbar(Player player, boolean evenSimulating) {
        Inventory inventory = player.getInventory();
        for (int slot = 0, size = Inventory.getSelectionSize(); slot < size; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(AllItems.WAND_OF_SYMMETRY) && stack.has(AllDataComponents.SYMMETRY_WAND) && stack.getOrDefault(AllDataComponents.SYMMETRY_WAND_ENABLE, false)
                && (evenSimulating || !stack.getOrDefault(AllDataComponents.SYMMETRY_WAND_SIMULATE, false))) {
                return true;
            }
        }
        return false;
    }

    public static @Nullable Problem checkBlock(Level level, BlockPos pos, BlockState state, ItemStack tool, boolean creative, Rules rules) {
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0) {
            return new Problem(Refusal.UNBREAKABLE, pos, state);
        }
        if (state.hasBlockEntity()) {
            return new Problem(Refusal.BLOCK_ENTITY, pos, state);
        }
        if (state.is(IMMUNE)) {
            return new Problem(Refusal.IMMUNE, pos, state);
        }
        if (Markers.isProtected(level, pos)) {
            return new Problem(Refusal.MARKED, pos, state);
        }
        if (rules.maxHardness() > 0 && hardness > rules.maxHardness()) {
            return new Problem(Refusal.TOO_HARD, pos, state);
        }
        if (!creative && state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) {
            return new Problem(Refusal.WRONG_TOOL, pos, state);
        }
        return null;
    }

    public static int wear(Level level, ItemStack tool, BlockPos pos, BlockState state) {
        Tool component = tool.get(DataComponents.TOOL);
        if (component == null || !tool.isDamageableItem() || state.getDestroySpeed(level, pos) == 0) {
            return 0;
        }
        return Math.max(0, component.damagePerBlock());
    }

    public static int usesLeft(ItemStack tool) {
        return tool.isDamageableItem() ? tool.getMaxDamage() - tool.getDamageValue() : -1;
    }

    public static boolean iceMelts(ItemStack tool, boolean creative) {
        return !creative && !EnchantmentHelper.hasTag(tool, EnchantmentTags.PREVENTS_ICE_MELTING);
    }

    public static Set<BlockPos> turnsToWater(Level level, Collection<BlockPos> cells, boolean iceMelts) {
        Set<BlockPos> water = new HashSet<>();
        Set<BlockPos> earlier = new HashSet<>();
        for (BlockPos pos : cells) {
            if (level.isLoaded(pos) && turnsToWater(level, pos, iceMelts, earlier, water)) {
                water.add(pos);
            }
            earlier.add(pos);
        }
        return water;
    }

    private static boolean turnsToWater(Level level, BlockPos pos, boolean iceMelts, Set<BlockPos> earlier, Set<BlockPos> water) {
        if (level.getFluidState(pos).is(FluidTags.WATER)) {
            return true;
        }
        if (!iceMelts || !(level.getBlockState(pos).getBlock() instanceof IceBlock)
            || level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)) {
            return false;
        }
        BlockPos below = pos.below();
        if (earlier.contains(below)) {
            return water.contains(below);
        }
        BlockState under = level.getBlockState(below);
        return under.is(BlockTags.ICE_MELTS_WHEN_DESTROYED_ABOVE) || under.liquid();
    }

    public static @Nullable Problem checkSurroundings(Level level, Collection<BlockPos> cells, Rules rules) {
        Set<BlockPos> mined = new HashSet<>(cells);
        Set<BlockPos> water = rules.waterCheck() ? turnsToWater(level, cells, rules.iceMelts()) : Set.of();
        for (BlockPos pos : cells) {
            BlockPos above = pos.above();
            if (!mined.contains(above) && !level.isOutsideBuildHeight(above)) {
                if (!level.isLoaded(above)) {
                    if (!level.isClientSide()) {
                        return new Problem(Refusal.NOT_LOADED, above, level.getBlockState(pos));
                    }
                } else {
                    BlockState state = level.getBlockState(above);
                    if (state.getBlock() instanceof Fallable) {
                        return new Problem(Refusal.FALLING, above.immutable(), state);
                    }
                }
            }
            if (!rules.lavaCheck() && !rules.waterCheck()) {
                continue;
            }
            if (water.contains(pos)) {
                return new Problem(Refusal.WATER, pos.immutable(), level.getBlockState(pos));
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (mined.contains(next) || level.isOutsideBuildHeight(next)) {
                    continue;
                }
                if (!level.isLoaded(next)) {
                    if (!level.isClientSide()) {
                        return new Problem(Refusal.NOT_LOADED, next, level.getBlockState(pos));
                    }
                    continue;
                }
                if (rules.lavaCheck() && level.getFluidState(next).is(FluidTags.LAVA)) {
                    return new Problem(Refusal.LAVA, next.immutable(), level.getBlockState(next));
                }
                if (rules.waterCheck() && level.getFluidState(next).is(FluidTags.WATER)) {
                    return new Problem(Refusal.WATER, next.immutable(), level.getBlockState(next));
                }
            }
        }
        return null;
    }

    public static @Nullable Problem checkPermission(ServerLevel level, ServerPlayer player, List<BlockPos> cells) {
        return checkPermission(level, player, cells, InteractionHand.OFF_HAND);
    }

    public static @Nullable Problem checkPermission(ServerLevel level, ServerPlayer player, List<BlockPos> cells, InteractionHand toolHand) {
        return checkPermission(level, player, cells, toolHand, true);
    }

    public static @Nullable Problem checkPermission(ServerLevel level, ServerPlayer player, List<BlockPos> cells, InteractionHand toolHand, boolean playerBreaks) {
        if (cells.isEmpty()) {
            return null;
        }
        BlockPos first = cells.getFirst();
        if (!player.mayBuild()) {
            return new Problem(Refusal.PROTECTED, first, level.getBlockState(first));
        }
        if (playerBreaks && symmetryWandInHotbar(player)) {
            return new Problem(Refusal.SYMMETRY, first, level.getBlockState(first));
        }
        return withTool(player, toolHand, () -> {
            for (BlockPos pos : cells) {
                BlockState state = level.getBlockState(pos);
                if (!level.mayInteract(player, pos)
                    || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                    || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, level.getBlockEntity(pos))) {
                    return new Problem(Refusal.PROTECTED, pos, state);
                }
            }
            return null;
        });
    }

    public static Outcome mine(ServerLevel level, ServerPlayer player, List<BlockPos> cells) {
        return mine(level, player, cells, InteractionHand.OFF_HAND);
    }

    public static Outcome mine(ServerLevel level, ServerPlayer player, List<BlockPos> cells, InteractionHand toolHand) {
        Set<Entity> drops = new LinkedHashSet<>();
        Outcome outcome = withTool(player, toolHand, () -> {
            boolean hadTool = !player.getMainHandItem().isEmpty();
            int mined = 0;
            for (BlockPos pos : cells) {
                BlockState before = level.getBlockState(pos);
                if (!needsMining(before)) {
                    continue;
                }
                if (hadTool && player.getMainHandItem().isEmpty()) {
                    return new Outcome(mined, pos, List.of());
                }
                AABB reach = new AABB(pos).inflate(DROP_REACH);
                Set<Entity> present = new HashSet<>(level.getEntitiesOfClass(Entity.class, reach, BlockMiner::isDrop));
                boolean destroyed = player.gameMode.destroyBlock(pos);
                if (!destroyed && level.getBlockState(pos) == before) {
                    return new Outcome(mined, pos, List.of());
                }
                mined++;
                for (Entity drop : level.getEntitiesOfClass(Entity.class, reach, BlockMiner::isDrop)) {
                    if (drop.isAlive() && !present.contains(drop)) {
                        drops.add(drop);
                    }
                }
            }
            return new Outcome(mined, null, List.of());
        });
        List<ItemStack> collected = new ArrayList<>();
        for (Entity drop : drops) {
            if (!drop.isAlive()) {
                continue;
            }
            if (drop instanceof ExperienceOrb orb) {
                orb.teleportTo(player.getX(), player.getY(), player.getZ());
                continue;
            }
            ItemEntity item = (ItemEntity) drop;
            ItemStack stack = item.getItem().copy();
            item.discard();
            collected.add(stack.copy());
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        }
        return new Outcome(outcome.mined(), outcome.stoppedAt(), collected);
    }

    private static boolean isDrop(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb;
    }

    private static <T> T withTool(ServerPlayer player, InteractionHand toolHand, Supplier<T> action) {
        return toolHand == InteractionHand.MAIN_HAND ? action.get() : withToolInMainHand(player, action);
    }

    private static <T> T withToolInMainHand(ServerPlayer player, Supplier<T> action) {
        ItemStack main = player.getMainHandItem();
        ItemStack tool = player.getOffhandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        try {
            return action.get();
        } finally {
            ItemStack used = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, used);
        }
    }
}

package dev.chaevsfe.trackwright.network;

import dev.chaevsfe.trackwright.Trackwright;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record PickupPayload(int version, CompoundTag fields) implements CustomPacketPayload {
    public static final int VERSION = 1;
    public static final String TRACK = "track";
    public static final String TARGET = "target";
    public static final String KEEP = "keep";
    public static final String AIM_X = "aimX";
    public static final String AIM_Y = "aimY";
    public static final String AIM_Z = "aimZ";
    public static final Type<PickupPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Trackwright.MOD_ID, "pickup"));
    public static final StreamCodec<ByteBuf, PickupPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, PickupPayload::version,
        ByteBufCodecs.COMPOUND_TAG, PickupPayload::fields,
        PickupPayload::new
    );

    public static PickupPayload of(BlockPos track, BlockPos target, BlockPos keep, Vec3 aim) {
        CompoundTag fields = new CompoundTag();
        fields.putLong(TRACK, track.asLong());
        fields.putLong(TARGET, target.asLong());
        fields.putLong(KEEP, keep.asLong());
        fields.putDouble(AIM_X, aim.x);
        fields.putDouble(AIM_Y, aim.y);
        fields.putDouble(AIM_Z, aim.z);
        return new PickupPayload(VERSION, fields);
    }

    public @Nullable BlockPos track() {
        return position(TRACK);
    }

    public @Nullable BlockPos target() {
        return position(TARGET);
    }

    public @Nullable BlockPos keep() {
        return position(KEEP);
    }

    public @Nullable Vec3 aim() {
        if (!fields.contains(AIM_X, Tag.TAG_ANY_NUMERIC) || !fields.contains(AIM_Y, Tag.TAG_ANY_NUMERIC) || !fields.contains(AIM_Z, Tag.TAG_ANY_NUMERIC)) {
            return null;
        }
        double x = fields.getDouble(AIM_X);
        double y = fields.getDouble(AIM_Y);
        double z = fields.getDouble(AIM_Z);
        return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z) ? new Vec3(x, y, z) : null;
    }

    private @Nullable BlockPos position(String key) {
        return fields.contains(key, Tag.TAG_ANY_NUMERIC) ? BlockPos.of(fields.getLong(key)) : null;
    }

    @Override
    public Type<PickupPayload> type() {
        return TYPE;
    }
}

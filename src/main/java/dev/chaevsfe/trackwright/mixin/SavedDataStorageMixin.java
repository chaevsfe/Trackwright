package dev.chaevsfe.trackwright.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.chaevsfe.trackwright.track.OldTrainData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

@Mixin(SavedDataStorage.class)
public class SavedDataStorageMixin {
    @Inject(method = "readTagFromDisk(Ljava/nio/file/Path;Lnet/minecraft/util/datafix/DataFixTypes;I)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private void trackwright$fixOldTrainData(Path path, DataFixTypes type, int version, CallbackInfoReturnable<CompoundTag> info) {
        OldTrainData.fix(path, info.getReturnValue(), version);
    }

    @WrapMethod(method = "readTagFromDisk(Ljava/nio/file/Path;Lnet/minecraft/util/datafix/DataFixTypes;I)Lnet/minecraft/nbt/CompoundTag;")
    private CompoundTag trackwright$fixOldTrainDataAfterReturn(Path path, DataFixTypes type, int version, Operation<CompoundTag> original) {
        CompoundTag tag = original.call(path, type, version);
        OldTrainData.fix(path, tag, version);
        return tag;
    }
}

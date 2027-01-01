package com.soundmimic.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.soundmimic.client.ClipBank;

import net.minecraft.client.sound.SoundLoader;
import net.minecraft.client.sound.StaticSound;
import net.minecraft.util.Identifier;

/** Serves recorded clips from memory as OpenAL-ready static sounds. */
@Mixin(SoundLoader.class)
public abstract class SoundLoaderMixin {
    @Inject(method = "loadStatic(Lnet/minecraft/util/Identifier;)Ljava/util/concurrent/CompletableFuture;",
            at = @At("HEAD"), cancellable = true)
    private void soundmimic$load(Identifier id, CallbackInfoReturnable<CompletableFuture<StaticSound>> cir) {
        StaticSound sound = ClipBank.staticSound(id);
        if (sound != null) cir.setReturnValue(CompletableFuture.completedFuture(sound));
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void soundmimic$close(CallbackInfo ci) {
        ClipBank.releaseBuffers();
    }
}

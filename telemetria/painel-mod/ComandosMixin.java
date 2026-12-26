package minhaserver.mixin;

import com.mojang.brigadier.ParseResults;
import minhaserver.Chat;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public class ComandosMixin {
    @Inject(method = "performCommand", at = @At("HEAD"))
    private void painel$anota(ParseResults<CommandSourceStack> lido, String texto, CallbackInfo ci) {
        Chat.comando(lido, texto);
    }
}

package minhaserver.mixin;

import minhaserver.Chat;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandSourceStack.class)
public class RespostasMixin {
    @Inject(method = "broadcastToAdmins", at = @At("HEAD"))
    private void painel$anota(Component m, CallbackInfo ci) {
        Chat.resposta((CommandSourceStack) (Object) this, m);
    }

    @Redirect(method = "broadcastToAdmins", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
    private void painel$foraDoJogo(ServerPlayer op, Component m) {}

    @Redirect(method = "sendSuccess", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/CommandSource;sendSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
    private void painel$foraDoChat(CommandSource quem, Component m, Supplier<Component> texto, boolean vaiParaOPainel) {
        ServerPlayer j = ((CommandSourceStack) (Object) this).getPlayer();
        if (vaiParaOPainel && j != null) j.sendOverlayMessage(m);
        else quem.sendSystemMessage(m);
    }
}

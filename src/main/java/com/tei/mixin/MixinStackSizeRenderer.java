package com.tei.mixin;

import appeng.api.storage.data.IAEItemStack;
import appeng.client.render.StackSizeRenderer;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import thaumicenergistics.client.gui.helpers.GenericStackSizeRenderer;
import thaumicenergistics.api.storage.IAEEssentiaStack;
import thaumicenergistics.item.ItemDummyAspect;

/**
 * Handles the final AE2 stack-size rendering call. The terminal can return a
 * virtual essentia item stack, but AE2's normal item renderer does not always
 * draw that stack in this terminal variant. Use Thaumic Energistics' renderer
 * implementation here, which follows AE2's native number format exactly.
 */
@Mixin(value = StackSizeRenderer.class, remap = false)
public abstract class MixinStackSizeRenderer {
    @Unique
    private static final GenericStackSizeRenderer TEI$RENDERER =
            new GenericStackSizeRenderer();

    @Inject(method = "renderStackSize", at = @At("HEAD"),
            cancellable = true, require = 1)
    private void tei$renderVirtualEssentia(
            FontRenderer fontRenderer, IAEItemStack stack,
            int xPos, int yPos, CallbackInfo callback) {
        if (stack == null || stack.getStackSize() <= 0L
                || !this.tei$isEssentiaVirtual(stack)) {
            return;
        }
        ItemStack representation = this.tei$getRepresentation(stack);
        if (representation.isEmpty()
                || !(representation.getItem() instanceof ItemDummyAspect)) {
            return;
        }

        TEI$RENDERER.renderStackSize(fontRenderer, stack, xPos, yPos);
        callback.cancel();
    }

    @Unique
    private ItemStack tei$getRepresentation(IAEItemStack stack) {
        if (stack == null) {
            return ItemStack.EMPTY;
        }

        net.minecraft.item.Item item = stack.getItem();
        if (!IAEEssentiaStack.class.isInstance(stack)
                && item != null && !(item instanceof ItemDummyAspect)) {
            return ItemStack.EMPTY;
        }
        ItemStack definition = stack.getDefinition();
        if (definition != null && !definition.isEmpty()) {
            return definition;
        }
        ItemStack representation = stack.asItemStackRepresentation();
        return representation == null ? ItemStack.EMPTY : representation;
    }

    @Unique
    private boolean tei$isEssentiaVirtual(IAEItemStack stack) {
        return stack != null
                && (IAEEssentiaStack.class.isInstance(stack)
                || stack.getItem() instanceof ItemDummyAspect);
    }
}

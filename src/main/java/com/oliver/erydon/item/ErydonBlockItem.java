package com.oliver.erydon.item;

import com.oliver.erydon.Erydon;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

public class ErydonBlockItem extends BlockItem {
    public ErydonBlockItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext tooltipContext, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> tooltip, TooltipFlag context) {
        super.appendHoverText(stack, tooltipContext, display, tooltip, context);

        if (tooltipContext != Item.TooltipContext.EMPTY || !context.isCreative()) {
            return;
        }

        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null || !Erydon.MOD_ID.equals(itemId.getNamespace())) {
            return;
        }

        for (String searchTerm : ErydonBlockCategories.searchTerms(itemId.getPath())) {
            tooltip.accept(Component.literal(searchTerm));
        }
    }
}

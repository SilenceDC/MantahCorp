package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.PatrolPlannerItem;
import com.silencedc.mantahcorp.robot.PatrolRoute;
import com.silencedc.mantahcorp.robot.RobotItem;
import com.silencedc.mantahcorp.tablet.CommandTabletItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MantahCorp.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MantahCorp.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MantahCorp.MOD_ID);

    public static final DeferredItem<CommandTabletItem> COMMAND_TABLET = ITEMS.registerItem("command_tablet",
            CommandTabletItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<RobotItem> BRAD = ITEMS.registerItem("brad",
            properties -> new RobotItem(ModEntities.BRAD, properties), new Item.Properties().stacksTo(1));

    public static final DeferredItem<RobotItem> BRAD_X = ITEMS.registerItem("brad_x",
            properties -> new RobotItem(ModEntities.BRAD_X, properties), new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> BRAD_X_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.BRAD_X_STATION);

    public static final DeferredItem<BlockItem> BRAD_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.BRAD_STATION);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PatrolRoute>> PATROL_ROUTE =
            COMPONENTS.registerComponentType("patrol_route", builder -> builder.persistent(PatrolRoute.CODEC).networkSynchronized(PatrolRoute.STREAM_CODEC));

    public static final DeferredItem<PatrolPlannerItem> PATROL_PLANNER = ITEMS.registerItem("patrol_planner",
            PatrolPlannerItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mantahcorp"))
                    .icon(() -> COMMAND_TABLET.get().getDefaultInstance())
                    .displayItems((parameters, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                    .build());

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    private ModItems() {}
}

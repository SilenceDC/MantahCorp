package com.silencedc.mantahcorp.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Domes;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.facility.Tracking;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Operator commands under /mantah. They give access to the foundation until the tools, collars and
 * tablet pages of later phases exist, and stay useful for server administration.
 */
public final class MantahCommand {
    private static final SimpleCommandExceptionType NOT_A_DINOSAUR = error("not_a_dinosaur");
    private static final SimpleCommandExceptionType NOT_REGISTERED = error("not_registered");
    private static final SimpleCommandExceptionType ALREADY_CHIPPED = error("already_chipped");
    private static final SimpleCommandExceptionType NOT_CHIPPED = error("not_chipped");
    private static final SimpleCommandExceptionType ALREADY_TRACKED = error("already_tracked");
    private static final SimpleCommandExceptionType NOT_TRACKED = error("not_tracked");
    private static final SimpleCommandExceptionType UNKNOWN_AREA = error("unknown_area");
    private static final SimpleCommandExceptionType DOME_BUSY = error("dome_busy");
    private static final SimpleCommandExceptionType UNKNOWN_DOME = error("unknown_dome");
    private static final SimpleCommandExceptionType MEDICAL_REFUSED = error("medical_refused");
    private static final SimpleCommandExceptionType AREA_EXISTS = error("area_exists");

    private static final SuggestionProvider<CommandSourceStack> AREAS = (context, builder) ->
            SharedSuggestionProvider.suggest(FacilityEvents.facility().data().areas().stream()
                    .map(area -> StringArgumentType.escapeIfRequired(area.name())), builder);

    private static final SuggestionProvider<CommandSourceStack> DOMES = (context, builder) ->
            SharedSuggestionProvider.suggest(FacilityEvents.facility().domes().all().stream()
                    .map(dome -> StringArgumentType.escapeIfRequired(dome.name())), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("mantah").requires(source -> source.hasPermission(2))
                .then(literal("status").executes(MantahCommand::status))
                .then(literal("dinosaur")
                        .then(literal("register").then(argument("dinosaur", EntityArgument.entity())
                                .executes(c -> registerDinosaur(c, ""))
                                .then(argument("name", StringArgumentType.greedyString())
                                        .executes(c -> registerDinosaur(c, StringArgumentType.getString(c, "name"))))))
                        .then(literal("unregister").then(argument("dinosaur", EntityArgument.entity())
                                .executes(MantahCommand::unregisterDinosaur)))
                        .then(literal("upset").then(argument("dinosaur", EntityArgument.entity())
                                .executes(MantahCommand::upsetDinosaur)))
                        .then(literal("assign").then(argument("dinosaur", EntityArgument.entity())
                                .then(argument("area", StringArgumentType.string()).suggests(AREAS)
                                        .executes(MantahCommand::assign))))
                        .then(literal("transfer").then(argument("dinosaur", EntityArgument.entity())
                                .then(argument("area", StringArgumentType.string()).suggests(AREAS)
                                        .executes(MantahCommand::transfer)))))
                .then(literal("area")
                        .then(literal("add").then(argument("name", StringArgumentType.string())
                                .then(argument("from", BlockPosArgument.blockPos())
                                        .then(argument("to", BlockPosArgument.blockPos())
                                                .executes(MantahCommand::addArea)))))
                        .then(literal("remove").then(argument("area", StringArgumentType.string()).suggests(AREAS)
                                .executes(MantahCommand::removeArea)))
                        .then(literal("seal").then(argument("area", StringArgumentType.string()).suggests(AREAS)
                                .executes(c -> seal(c, true))))
                        .then(purposeCommand())
                        .then(literal("unseal").then(argument("area", StringArgumentType.string()).suggests(AREAS)
                                .executes(c -> seal(c, false)))))
                .then(literal("tracker")
                        .then(literal("implant").then(argument("dinosaur", EntityArgument.entity()).executes(MantahCommand::implantTracker)))
                        .then(literal("remove").then(argument("dinosaur", EntityArgument.entity()).executes(MantahCommand::removeTracker))))
                .then(literal("chip")
                        .then(literal("implant").then(argument("dinosaur", EntityArgument.entity()).executes(MantahCommand::implant)))
                        .then(literal("remove").then(argument("dinosaur", EntityArgument.entity()).executes(MantahCommand::removeChip)))
                        .then(literal("emergency").executes(MantahCommand::emergency)))
                .then(literal("connect").then(argument("from", BlockPosArgument.blockPos())
                        .then(argument("to", BlockPosArgument.blockPos()).executes(MantahCommand::connect))))
                .then(literal("dome")
                        .then(literal("build").then(argument("name", StringArgumentType.string())
                                .then(argument("center", BlockPosArgument.blockPos())
                                        .then(argument("radius", IntegerArgumentType.integer(DomeShape.MIN_RADIUS, DomeShape.MAX_RADIUS))
                                                .then(argument("height", IntegerArgumentType.integer(DomeShape.MIN_HEIGHT, DomeShape.MAX_HEIGHT))
                                                        .executes(c -> buildDome(c, DomeEntrances.PEOPLE, false))
                                                        .then(entrances(DomeEntrances.PEOPLE)).then(entrances(DomeEntrances.LARGE)).then(entrances(DomeEntrances.BOTH)))))))
                        .then(literal("remove").then(argument("dome", StringArgumentType.string()).suggests(DOMES).executes(MantahCommand::removeDome)))
                        .then(literal("supports").then(argument("dome", StringArgumentType.string()).suggests(DOMES)
                                .then(literal("on").executes(c -> setSupports(c, true))).then(literal("off").executes(c -> setSupports(c, false)))))
                        .then(climateCommand()))
                .then(literal("medical")
                        .then(literal("help").then(argument("dinosaur", EntityArgument.entity())
                                .executes(c -> medical(c, id -> FacilityEvents.facility().medical().dispatch(id, c.getSource().getTextName())))))
                        .then(literal("quarantine").then(argument("dinosaur", EntityArgument.entity())
                                .executes(c -> medical(c, id -> FacilityEvents.facility().medical().quarantine(id, c.getSource().getTextName())))))
                        .then(literal("return").then(argument("dinosaur", EntityArgument.entity())
                                .executes(c -> medical(c, id -> FacilityEvents.facility().medical().release(id, c.getSource().getTextName())))))
                        .then(literal("automatic").executes(c -> setMedicine(c, true)))
                        .then(literal("manual").executes(c -> setMedicine(c, false))))
                .then(literal("supply").then(literal("call").executes(MantahCommand::callPlane)))
                .then(settings())
                .then(literal("lockdown")
                        .then(literal("start").executes(c -> setLockdown(c, true)))
                        .then(literal("end").executes(c -> setLockdown(c, false))))
                .then(literal("response")
                        .then(literal("automatic").executes(c -> setResponse(c, true)))
                        .then(literal("manual").executes(c -> setResponse(c, false))))
                .then(accessCommand()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> entrances(DomeEntrances entrances) {
        return literal(entrances.name().toLowerCase(Locale.ROOT)).executes(c -> buildDome(c, entrances, false))
                .then(literal("dig").executes(c -> buildDome(c, entrances, true)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> purposeCommand() {
        var area = argument("area", StringArgumentType.string()).suggests(AREAS);
        for (AreaPurpose purpose : AreaPurpose.values()) {
            String name = purpose.name().toLowerCase(Locale.ROOT);
            area.then(literal(name).executes(c -> {
                ContainmentArea found = area(c);
                FacilityEvents.facility().areas().dedicate(found.id(), purpose);
                reply(c, "area_purpose", found.name(), name);
                return 1;
            }));
        }
        return literal("purpose").then(area);
    }

    private static int medical(CommandContext<CommandSourceStack> context, Predicate<UUID> order) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        if (!order.test(entity.getUUID())) {
            throw MEDICAL_REFUSED.create();
        }
        reply(context, "medical_ordered", entity.getDisplayName());
        return 1;
    }

    private static int setMedicine(CommandContext<CommandSourceStack> context, boolean automatic) {
        FacilityEvents.facility().medical().setAutomatic(automatic, context.getSource().getTextName());
        reply(context, "medical_mode", Component.translatable("command.mantahcorp.response." + (automatic ? "automatic" : "manual")));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> climateCommand() {
        var dome = argument("dome", StringArgumentType.string()).suggests(DOMES);
        for (ClimatePreset preset : ClimatePreset.values()) {
            dome.then(literal(preset.name().toLowerCase(Locale.ROOT)).executes(c -> setClimate(c, climate -> climate.with(preset))));
        }
        for (DomeWeather weather : DomeWeather.values()) {
            dome.then(literal(weather.name().toLowerCase(Locale.ROOT)).executes(c -> setClimate(c, climate -> climate.with(weather))));
        }
        return literal("climate").then(dome);
    }

    private static int buildDome(CommandContext<CommandSourceStack> context, DomeEntrances entrances, boolean dig) throws CommandSyntaxException {
        Domes.Plan plan = FacilityEvents.facility().domes().build(context.getSource().getLevel(), BlockPosArgument.getBlockPos(context, "center"),
                StringArgumentType.getString(context, "name"),
                new DomeShape(IntegerArgumentType.getInteger(context, "radius"), IntegerArgumentType.getInteger(context, "height")),
                Direction.SOUTH, entrances, dig, false);
        Component message = Component.translatable("message.mantahcorp.dome." + plan.name().toLowerCase(Locale.ROOT));
        if (plan != Domes.Plan.STARTED) {
            context.getSource().sendFailure(message);
            return 0;
        }
        context.getSource().sendSuccess(() -> message, true);
        return 1;
    }

    private static int removeDome(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        DomeRecord dome = dome(context);
        FacilityEvents.facility().domes().remove(dome.id());
        reply(context, "dome_removing", dome.name());
        return 1;
    }

    private static int setSupports(CommandContext<CommandSourceStack> context, boolean supports) throws CommandSyntaxException {
        DomeRecord dome = dome(context);
        if (!FacilityEvents.facility().domes().setSupports(dome.id(), supports)) {
            throw DOME_BUSY.create();
        }
        reply(context, "dome_supports", dome.name());
        return 1;
    }

    private static int setClimate(CommandContext<CommandSourceStack> context, UnaryOperator<Climate> change) throws CommandSyntaxException {
        DomeRecord dome = dome(context);
        FacilityEvents.facility().domes().setClimate(dome.id(), change.apply(dome.climate()), context.getSource().getTextName());
        reply(context, "dome_climate", dome.name());
        return 1;
    }

    private static DomeRecord dome(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return FacilityEvents.facility().domes().byName(StringArgumentType.getString(context, "dome")).orElseThrow(UNKNOWN_DOME::create);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> accessCommand() {
        var player = argument("player", GameProfileArgument.gameProfile());
        for (AccessLevel level : AccessLevel.values()) {
            player.then(literal(level.name().toLowerCase(Locale.ROOT)).executes(c -> setAccess(c, level)));
        }
        return literal("access").then(player);
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        Facility f = FacilityEvents.facility();
        reply(context, "status", f.data().dinosaurs().size(), f.liveDinosaurs().all().size(), f.data().units().size(),
                f.data().areas().size(), f.security().incidents().size(), f.mindControl().chips().size(),
                Component.translatable("command.mantahcorp.response." + (f.security().automaticResponse() ? "automatic" : "manual")),
                f.data().cases().size(), f.data().bays().size(), Component.translatable("command.mantahcorp.response." + (f.data().automaticMedicine() ? "automatic" : "manual")),
                f.data().cameras().size(), f.center().screens().size(), f.data().reports().size(),
                f.data().devices(DeviceRecord.Type.DEPOT).size(), f.data().settings().value(Setting.FEEDING), f.data().settings().supplyDays(),
                f.data().settings().value(Setting.POWER), f.data().grids().size(), f.data().grids().stream().filter(grid -> grid.state().on()).count());
        return 1;
    }

    private static int registerDinosaur(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        DinosaurRecord record = FacilityEvents.facility().register(entity, name).orElseThrow(NOT_A_DINOSAUR::create);
        reply(context, "registered", record.name(), record.tag());
        return 1;
    }

    private static int unregisterDinosaur(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        if (!FacilityEvents.facility().unregister(entity.getUUID())) {
            throw NOT_REGISTERED.create();
        }
        reply(context, "unregistered", entity.getDisplayName());
        return 1;
    }

    /** To see an outbreak without waiting for one. */
    private static int upsetDinosaur(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        if (FacilityEvents.facility().data().dinosaur(entity.getUUID()) == null) {
            throw NOT_REGISTERED.create();
        }
        boolean gate = FacilityEvents.facility().behavior().provoke(entity.getUUID());
        reply(context, gate ? "upset" : "upset_no_gate", entity.getDisplayName());
        return 1;
    }

    private static int implant(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        switch (FacilityEvents.facility().mindControl().implant(entity, true)) {
            case NOT_A_DINOSAUR -> throw NOT_A_DINOSAUR.create();
            case ALREADY_CHIPPED -> throw ALREADY_CHIPPED.create();
            default -> reply(context, "chip_implanted", entity.getDisplayName());
        }
        return 1;
    }

    private static int removeChip(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        if (!FacilityEvents.facility().mindControl().remove(entity.getUUID())) {
            throw NOT_CHIPPED.create();
        }
        reply(context, "chip_removed", entity.getDisplayName());
        return 1;
    }

    private static int implantTracker(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        switch (FacilityEvents.facility().tracking().implant(entity, true)) {
            case NOT_A_DINOSAUR -> throw NOT_A_DINOSAUR.create();
            case ALREADY_TRACKED -> throw ALREADY_TRACKED.create();
            default -> reply(context, "tracker_implanted", entity.getDisplayName());
        }
        return 1;
    }

    private static int removeTracker(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        if (FacilityEvents.facility().tracking().remove(entity, true) != Tracking.Result.REMOVED) {
            throw NOT_TRACKED.create();
        }
        reply(context, "tracker_removed", entity.getDisplayName());
        return 1;
    }

    private static int seal(CommandContext<CommandSourceStack> context, boolean sealed) throws CommandSyntaxException {
        ContainmentArea area = area(context);
        FacilityEvents.facility().areas().seal(area.id(), sealed, context.getSource().getTextName());
        reply(context, sealed ? "area_sealed" : "area_unsealed", area.name());
        return 1;
    }

    private static int emergency(CommandContext<CommandSourceStack> context) {
        int stopped = FacilityEvents.facility().mindControl().emergencyStop(context.getSource().getTextName());
        reply(context, "emergency", stopped);
        return stopped;
    }

    /** Does what the builder's tool does with two marked blocks. */
    private static int connect(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String result = BuilderToolItem.connect(FacilityEvents.facility(), context.getSource().getLevel(),
                BlockPosArgument.getLoadedBlockPos(context, "from"), BlockPosArgument.getLoadedBlockPos(context, "to"));
        Component message = Component.translatable("message.mantahcorp.builder." + result);
        if (!result.startsWith("connected")) {
            context.getSource().sendFailure(message);
            return 0;
        }
        context.getSource().sendSuccess(() -> message, true);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> settings() {
        var setting = literal("setting");
        for (Setting one : Setting.values()) {
            setting.then(literal(one.key()).then(literal("next").executes(c -> turn(c, one, true))).then(literal("previous").executes(c -> turn(c, one, false))));
        }
        return setting;
    }

    private static int turn(CommandContext<CommandSourceStack> context, Setting setting, boolean forward) {
        Facility f = FacilityEvents.facility();
        f.change(setting, forward, context.getSource().getTextName());
        reply(context, "setting", Component.translatable("tablet.mantahcorp.setting." + setting.key()), f.data().settings().value(setting));
        return 1;
    }

    private static int callPlane(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Component answer = Component.translatable("message.mantahcorp.flight." + FacilityEvents.facility().flights().call(context.getSource().getPlayerOrException()).name().toLowerCase(Locale.ROOT));
        context.getSource().sendSuccess(() -> answer, true);
        return 1;
    }

    private static int setLockdown(CommandContext<CommandSourceStack> context, boolean lockdown) {
        FacilityEvents.facility().setLockdown(lockdown, context.getSource().getTextName());
        reply(context, lockdown ? "lockdown_on" : "lockdown_off");
        return 1;
    }

    private static int assign(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        ContainmentArea area = area(context);
        if (!FacilityEvents.facility().assign(entity.getUUID(), Optional.of(area.id()))) {
            throw NOT_REGISTERED.create();
        }
        reply(context, "assigned", entity.getDisplayName(), area.name());
        return 1;
    }

    private static int transfer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "dinosaur");
        ContainmentArea area = area(context);
        if (!FacilityEvents.facility().transfer(entity.getUUID(), area.id())) {
            throw NOT_REGISTERED.create();
        }
        reply(context, "transferred", entity.getDisplayName(), area.name());
        return 1;
    }

    private static int addArea(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        BlockPos from = BlockPosArgument.getBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getBlockPos(context, "to");
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), StringArgumentType.getString(context, "name"),
                context.getSource().getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        if (!FacilityEvents.facility().addArea(area)) {
            throw AREA_EXISTS.create();
        }
        reply(context, "area_added", area.name());
        return 1;
    }

    private static int removeArea(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ContainmentArea area = area(context);
        FacilityEvents.facility().removeArea(area.id());
        reply(context, "area_removed", area.name());
        return 1;
    }

    private static int setResponse(CommandContext<CommandSourceStack> context, boolean automatic) {
        FacilityEvents.facility().setAutomaticResponse(automatic, context.getSource().getTextName());
        reply(context, "response_set", Component.translatable("command.mantahcorp.response." + (automatic ? "automatic" : "manual")));
        return 1;
    }

    private static int setAccess(CommandContext<CommandSourceStack> context, AccessLevel level) throws CommandSyntaxException {
        for (GameProfile profile : GameProfileArgument.getGameProfiles(context, "player")) {
            FacilityEvents.facility().setAccess(profile.getId(), profile.getName(), level);
            reply(context, "access_set", profile.getName(), level.name().toLowerCase(Locale.ROOT));
        }
        return 1;
    }

    private static ContainmentArea area(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return FacilityEvents.facility().areaByName(StringArgumentType.getString(context, "area")).orElseThrow(UNKNOWN_AREA::create);
    }

    private static void reply(CommandContext<CommandSourceStack> context, String key, Object... args) {
        context.getSource().sendSuccess(() -> Component.translatable("command.mantahcorp." + key, args), true);
    }

    private static SimpleCommandExceptionType error(String key) {
        return new SimpleCommandExceptionType(Component.translatable("command.mantahcorp.error." + key));
    }

    private MantahCommand() {}
}

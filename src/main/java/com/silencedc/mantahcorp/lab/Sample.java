package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** What is in the tube: a little blood, and a label. */
public record Sample(String species, String speciesName, String from) {
    public static final Codec<Sample> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("species").forGetter(Sample::species),
            Codec.STRING.fieldOf("species_name").forGetter(Sample::speciesName),
            Codec.STRING.fieldOf("from").forGetter(Sample::from)
    ).apply(i, Sample::new));

    public static final StreamCodec<ByteBuf, Sample> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Sample::species, ByteBufCodecs.STRING_UTF8, Sample::speciesName, ByteBufCodecs.STRING_UTF8, Sample::from, Sample::new);
}

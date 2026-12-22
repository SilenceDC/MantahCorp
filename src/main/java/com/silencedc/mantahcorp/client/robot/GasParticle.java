package com.silencedc.mantahcorp.client.robot;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** A puff of tranquilizer gas: shoots out, slows down, swells and thins out. */
public final class GasParticle extends TextureSheetParticle {
    private final float fullSize;

    private GasParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        xd = dx;
        yd = dy;
        zd = dz;
        friction = 0.92F;
        lifetime = 40 + random.nextInt(25);
        fullSize = 0.55F + random.nextFloat() * 0.5F;
        quadSize = 0.12F;
        roll = random.nextFloat() * (float) (Math.PI * 2);
        oRoll = roll;
        float shade = 0.85F + random.nextFloat() * 0.15F;
        setColor(shade, 0.8F * shade, 0.5F * shade);
        alpha = 0.6F;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float grown = (float) age / lifetime;
        quadSize = 0.12F + (fullSize - 0.12F) * (float) Math.sqrt(grown);
        alpha = 0.6F * (1 - grown);
        oRoll = roll;
        roll += 0.01F;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new GasParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}

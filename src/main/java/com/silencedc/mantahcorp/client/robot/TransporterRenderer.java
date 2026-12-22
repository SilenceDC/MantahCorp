package com.silencedc.mantahcorp.client.robot;

import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.animation.AnimationState;

/** The transporter. Its wheels turn exactly as far as it drives, and its lights blink while it works. */
public final class TransporterRenderer extends RobotRenderer<TransporterEntity> {
    private static final int AMBER = 0xFFFFB820;
    private static final int DIMMED = 0xFF8A5A14;
    private static final int WHEELS = 5;

    public TransporterRenderer(EntityRendererProvider.Context context) {
        super(context, new TransporterModel(), 1.9F);
    }

    @Override
    protected int glow(TransporterEntity transporter, String bone) {
        if (!bone.equals("eyes")) {
            return NOT_GLOWING;
        }
        if (transporter.stance() == RobotStance.STANDING) {
            boolean blink = transporter.isAlert() && transporter.tickCount % 20 >= 11;
            return blink || transporter.getPassengers().isEmpty() ? DIMMED : AMBER;
        }
        return super.glow(transporter, bone);
    }

    private static final class TransporterModel extends Model<TransporterEntity> {
        TransporterModel() {
            super("transporter");
        }

        @Override
        public void setCustomAnimations(TransporterEntity transporter, long instanceId, AnimationState<TransporterEntity> state) {
            float turn = -transporter.wheelTurn(state.getPartialTick());
            for (int i = 0; i < WHEELS; i++) {
                turn("wheel_l" + i, 0, turn);
                turn("wheel_r" + i, 0, turn);
            }
        }
    }
}

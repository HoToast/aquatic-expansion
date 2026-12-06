package aquaticexpansion.client;

import net.minecraft.client.model.HumanoidModel;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

public final class FlintlockArmPoses {
    private FlintlockArmPoses() {
    }

    public static final EnumProxy<HumanoidModel.ArmPose> SINGLE_HAND = new EnumProxy<>(
            HumanoidModel.ArmPose.class, false, (IArmPoseTransformer) FlintlockClient::poseArms);
    public static final EnumProxy<HumanoidModel.ArmPose> BOTH_HANDS = new EnumProxy<>(
            HumanoidModel.ArmPose.class, true, (IArmPoseTransformer) FlintlockClient::poseArms);
}

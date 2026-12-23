package com.silencedc.mantahcorp.client.medical;

import com.silencedc.mantahcorp.medical.ScanReport;
import net.minecraft.client.Minecraft;

/** Entry points for messages from the server. */
public final class MedicalClient {
    public static void showScan(ScanReport report) {
        Minecraft.getInstance().setScreen(new ScanScreen(report));
    }

    private MedicalClient() {}
}

package com.aigcs.e2generator.client;

import java.util.List;
import java.util.Locale;

import com.aigcs.e2generator.ClientConfig;
import com.aigcs.e2generator.core.WorldShape;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 在 F3 调试界面的 {@code XYZ} 行下方显示纬度、经度与海拔。
 * <p>
 * 使用 NeoForge 的 {@link CustomizeGuiOverlayEvent.DebugText}，不注入原版调试界面，
 * 因此与其它修改 F3 的模组兼容性更好。
 */
public final class DebugScreenInfo {

    private DebugScreenInfo() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(DebugScreenInfo::onDebugText);
    }

    private static void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
        if (!ClientConfig.SHOW_DEBUG_COORDINATES.get()) {
            return;
        }
        WorldShape shape = ClientWorldShape.get();
        LocalPlayer player = Minecraft.getInstance().player;
        if (shape == null || player == null) {
            return;
        }
        String line = Component.translatable("e2generator.debug.coordinates",
                formatLatitude(shape.latitudeAt(player.getZ())),
                formatLongitude(shape.longitudeAt(player.getX(), player.getZ())),
                String.format(Locale.ROOT, "%.1f", player.getY())).getString();

        List<String> left = event.getLeft();
        int index = -1;
        for (int i = 0; i < left.size(); i++) {
            if (left.get(i).startsWith("XYZ:")) {
                index = i;
                break;
            }
        }
        if (index >= 0) {
            left.add(index + 1, line);
        } else {
            left.add(line);
        }
    }

    private static String formatLatitude(double degrees) {
        double value = Math.abs(degrees);
        String number = String.format(Locale.ROOT, ClientConfig.SHOW_DECIMALS.get() ? "%.3f" : "%.0f", value);
        return number + "°" + (degrees >= 0.0 ? "N" : "S");
    }

    private static String formatLongitude(double degrees) {
        double value = Math.abs(degrees);
        String number = String.format(Locale.ROOT, ClientConfig.SHOW_DECIMALS.get() ? "%.3f" : "%.0f", value);
        return number + "°" + (degrees >= 0.0 ? "E" : "W");
    }
}

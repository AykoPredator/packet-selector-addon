package com.example.addon.modules;

import com.example.addon.AddonTemplate;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.hit.BlockHitResult;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class PacketMinePlus extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> extraSwings = sgGeneral.add(
        new IntSetting.Builder()
            .name("extra-swings")
            .description("Number of extra swing packets to send immediately when mining starts.")
            .defaultValue(5)
            .min(0)
            .sliderMax(20)
            .build()
    );

    private final Setting<Double> delayMs = sgGeneral.add(
        new DoubleSetting.Builder()
            .name("delay-ms")
            .description("Delay (ms) before sending the final break packet.")
            .defaultValue(225.3)
            .min(0)
            .sliderMax(1000)
            .build()
    );

    private final List<PendingBreak> pendingBreaks = new ArrayList<>();

    public PacketMinePlus() {
        super(AddonTemplate.CATEGORY, "packetmine-plus", "Crash-safe delayed PacketMine with extra swings and fractional delays.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        // 1️⃣ Detect if player is looking at a block
        if (mc.crosshairTarget instanceof BlockHitResult hit) {
            BlockPos targetPos = hit.getBlockPos();
            Direction face = hit.getSide();

            // Check if this block is already scheduled
            boolean alreadyScheduled = false;
            for (PendingBreak pb : pendingBreaks) {
                if (pb.pos.equals(targetPos)) {
                    alreadyScheduled = true;
                    break;
                }
            }

            // Check if player is holding left click
            if (!alreadyScheduled && mc.options.attackKey.isPressed()) {
                // 2️⃣ Send extra swings immediately
                for (int i = 0; i < extraSwings.get(); i++) {
                    mc.player.networkHandler.sendPacket(new HandSwingC2SPacket(Hand.MAIN_HAND));
                }

                // 3️⃣ Schedule delayed break using System.nanoTime() for fractional ms
                long breakTimeNano = System.nanoTime() + (long)(delayMs.get() * 1_000_000); // ms → ns
                pendingBreaks.add(new PendingBreak(targetPos, face, breakTimeNano));
            }
        }

        // 4️⃣ Handle scheduled breaks
        long nowNano = System.nanoTime();
        Iterator<PendingBreak> it = pendingBreaks.iterator();

        while (it.hasNext()) {
            PendingBreak pb = it.next();
            if (nowNano >= pb.breakTimeNano) {
                mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.START_DESTROY_BLOCK,
                    pb.pos,
                    pb.face
                ));
                mc.player.networkHandler.sendPacket(new PlayerActionC2SPacket(
                    PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK,
                    pb.pos,
                    pb.face
                ));
                it.remove();
            }
        }
    }

    private static class PendingBreak {
        BlockPos pos;
        Direction face;
        long breakTimeNano;

        PendingBreak(BlockPos pos, Direction face, long breakTimeNano) {
            this.pos = pos;
            this.face = face;
            this.breakTimeNano = breakTimeNano;
        }
    }
}

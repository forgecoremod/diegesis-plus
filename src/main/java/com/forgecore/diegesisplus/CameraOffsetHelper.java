package com.forgecore.diegesisplus;

import com.mojang.blaze3d.platform.Window;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.api.scene.Transform;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.Optional;

public final class CameraOffsetHelper {
    private static final double KEEP_WIDTH = 16.0 / 9.0;

    private static boolean viewerChecked;
    private static String viewerName;

    private static BlockPos lastBookStationPos;
    private static Vec3 lastCameraRight = Vec3.ZERO;
    private static Vec3 lastCameraShiftDelta = Vec3.ZERO;

    private static BlockPos lastShiftStationPos;
    private static double currentSignedFraction;
    private static double currentBookMirror;
    private static long lastShiftNanos;

    private static StationView activeBookView;
    private static float activeBookOpen;

    private CameraOffsetHelper() {
    }

    public static String viewerName() {
        if (!viewerChecked) {
            viewerChecked = true;
            ModList mods = ModList.get();
            if (mods != null) {
                if (mods.isLoaded("jei")) {
                    viewerName = "JEI";
                } else if (mods.isLoaded("emi")) {
                    viewerName = "EMI";
                }
            }
        }
        return viewerName;
    }

    public static boolean hasRecipeViewer() {
        return viewerName() != null;
    }

    public static boolean supportsJei(ResourceLocation stationId) {
        String ns = stationId.getNamespace();
        if ("handson_vanilla".equals(ns)) {
            return !"mount".equals(stationId.getPath());
        }
        return "handson_delight".equals(ns) || "handson_letsdo".equals(ns);
    }

    public static boolean hasBookNode(ClientStation station) {
        return station != null && station.scene() != null && station.scene().node("book_open") != null;
    }

    public static boolean canLiveShiftSide(ClientStation station) {
        return DiegesisPlusConfig.effectiveRecipeMode() == DiegesisPlusConfig.RecipeMode.BOOK && hasBookNode(station);
    }

    public static boolean canLiveShiftOffset(ClientStation station) {
        return effectiveSide(station) != null;
    }

    public static void beginBookFrame(StationView view, float open) {
        if (view != null && DiegesisClient.focusedStation().map(s -> s.pos().equals(view.pos())).orElse(false)) {
            activeBookView = view;
            activeBookOpen = open;
        } else {
            activeBookView = null;
            activeBookOpen = 0.0F;
        }
    }

    public static void endBookFrame() {
        activeBookView = null;
        activeBookOpen = 0.0F;
    }

    public static void updateBookTransform(ClientStation station, Vec3 baseCameraPos, Vec3 cameraRight, Vec3 cameraShiftDelta) {
        if (station == null) {
            clearBookTransform();
            return;
        }
        lastBookStationPos = station.pos();
        lastCameraRight = cameraRight;
        lastCameraShiftDelta = cameraShiftDelta;
    }

    public static void clearBookTransform() {
        lastBookStationPos = null;
        lastCameraRight = Vec3.ZERO;
        lastCameraShiftDelta = Vec3.ZERO;
    }

    private static boolean isBookStationReady(StationView view) {
        return view != null
                && DiegesisPlusConfig.shouldShowRecipeBook()
                && lastBookStationPos != null
                && lastBookStationPos.equals(view.pos())
                && lastCameraRight.lengthSqr() > 1.0E-8;
    }

    private static Vec3 computeBookWorldDelta(StationView view, NodeView node, float open) {
        if (node == null || open <= 0.0F || !isBookStationReady(view)) {
            return null;
        }
        Vec3 total = Vec3.ZERO;
        if (currentBookMirror > 1.0E-4) {
            Vector3fc defPos = node.definition().transform().pos();
            Vec3 bookHomeWorld = view.toWorld(defPos.x(), defPos.y(), defPos.z());
            Vec3 stationCenter = Vec3.atCenterOf(view.pos());
            double sideOffset = bookHomeWorld.subtract(stationCenter).dot(lastCameraRight);
            if (sideOffset < -0.05) {
                total = total.add(lastCameraRight.scale(-2.0 * sideOffset * currentBookMirror));
            }
        }
        if (lastCameraShiftDelta.lengthSqr() > 1.0E-8) {
            total = total.add(lastCameraShiftDelta);
        }
        if (total.lengthSqr() < 1.0E-8) {
            return null;
        }
        float weight = open * open * (3.0F - 2.0F * open);
        return total.scale(weight);
    }

    public static float[] bookSceneOffset(StationView view, float open) {
        if (view == null) {
            return null;
        }
        NodeView node = view.node("book_open").orElse(null);
        Vec3 delta = computeBookWorldDelta(view, node, open);
        if (delta == null) {
            return null;
        }
        Vec3 o = view.toWorld(0.0F, 0.0F, 0.0F);
        Vec3 ax = view.toWorld(1.0F, 0.0F, 0.0F).subtract(o);
        Vec3 ay = view.toWorld(0.0F, 1.0F, 0.0F).subtract(o);
        Vec3 az = view.toWorld(0.0F, 0.0F, 1.0F).subtract(o);
        if (ax.lengthSqr() < 1.0E-8 || ay.lengthSqr() < 1.0E-8 || az.lengthSqr() < 1.0E-8) {
            return null;
        }
        return new float[] {
                (float) (delta.dot(ax) / ax.lengthSqr()),
                (float) (delta.dot(ay) / ay.lengthSqr()),
                (float) (delta.dot(az) / az.lengthSqr())
        };
    }

    public static Vector3f bookHomePosition(StationView view, NodeView node, float open) {
        if (activeBookView != null && view != null && activeBookView.pos().equals(view.pos())) {
            activeBookOpen = open;
        }
        if (view == null || node == null) {
            return null;
        }
        float[] offset = bookSceneOffset(view, open);
        if (offset == null) {
            return null;
        }
        return new Vector3f(node.definition().transform().pos()).add(offset[0], offset[1], offset[2]);
    }

    private static Quaternionf bookMirroredOwn(StationView view, NodeView node, float open) {
        if (node == null || open <= 0.0F || currentBookMirror <= 1.0E-4 || !isBookStationReady(view)) {
            return null;
        }
        Vec3 o = view.toWorld(0.0F, 0.0F, 0.0F);
        Vec3 ax = view.toWorld(1.0F, 0.0F, 0.0F).subtract(o);
        Vec3 ay = view.toWorld(0.0F, 1.0F, 0.0F).subtract(o);
        Vec3 az = view.toWorld(0.0F, 0.0F, 1.0F).subtract(o);
        if (ax.lengthSqr() < 1.0E-8 || ay.lengthSqr() < 1.0E-8 || az.lengthSqr() < 1.0E-8) {
            return null;
        }

        Vector3f rScene = new Vector3f(
                (float) (lastCameraRight.dot(ax) / ax.lengthSqr()),
                0.0F,
                (float) (lastCameraRight.dot(az) / az.lengthSqr())
        );
        if (rScene.lengthSquared() < 1.0E-6F) {
            return null;
        }
        rScene.normalize();

        Quaternionf own = Transform.toQuaternion(node.definition().transform().rotation(), new Quaternionf());
        Vector3f n0 = own.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f t0 = own.transform(new Vector3f(0.0F, 0.0F, 1.0F));

        Vector3f n1 = new Vector3f(n0).fma(-2.0F * n0.dot(rScene), rScene).normalize();
        Vector3f t1 = new Vector3f(t0).fma(-2.0F * t0.dot(rScene), rScene).normalize();
        Vector3f l1 = new Vector3f(n1).cross(t1);
        if (l1.lengthSquared() < 1.0E-6F) {
            return null;
        }
        l1.normalize();
        t1 = new Vector3f(l1).cross(n1).normalize();

        Quaternionf targetOwn = new Matrix3f(l1, n1, t1).getNormalizedRotation(new Quaternionf());
        float weight = (float) currentBookMirror * (open * open * (3.0F - 2.0F * open));
        return new Quaternionf(own).slerp(targetOwn, weight);
    }

    public static Quaternionf applyBookMirrorFacing(StationView view, NodeView node, float open, Quaternionf turn) {
        if (turn == null) {
            return null;
        }
        Quaternionf lerpedOwn = bookMirroredOwn(view, node, open);
        if (lerpedOwn == null) {
            return null;
        }
        Quaternionf own = Transform.toQuaternion(node.definition().transform().rotation(), new Quaternionf());
        Quaternionf localMirror = new Quaternionf(own).conjugate().mul(lerpedOwn);
        return new Quaternionf(turn).mul(localMirror);
    }

    public static void applyBookMirrorToQuaternion(StationView view, NodeView node, Quaternionf target) {
        Quaternionf lerpedOwn = bookMirroredOwn(view, node, 1.0F);
        if (lerpedOwn != null) {
            target.set(lerpedOwn);
        }
    }

    public static Vector3f bookOnScene(NodeView node, float x, float y) {
        if (activeBookView == null || node == null) {
            return null;
        }
        Quaternionf lerpedOwn = bookMirroredOwn(activeBookView, node, activeBookOpen);
        if (lerpedOwn == null) {
            return null;
        }
        float base = node.definition().transform().scale().x();
        return lerpedOwn.transform(new Vector3f(x * base, 0.0F, y * base));
    }

    public static float[] bookOnScreen(StationView view, NodeView node, Vector3f origin) {
        if (view == null || node == null || origin == null) {
            return null;
        }
        float open = activeBookView != null && activeBookView.pos().equals(view.pos()) ? activeBookOpen : 1.0F;
        Quaternionf lerpedOwn = bookMirroredOwn(view, node, open);
        if (lerpedOwn == null) {
            return null;
        }
        float base = node.definition().transform().scale().x();
        Vector3f across = lerpedOwn.transform(new Vector3f(base, 0.0F, 0.0F));
        Vector3f up = lerpedOwn.transform(new Vector3f(0.0F, 0.0F, base));
        Vector3f normal = lerpedOwn.transform(new Vector3f(0.0F, 1.0F, 0.0F));

        float[] corners = new float[8];
        for (int i = 0; i < 4; i++) {
            float screenX = i == 1 || i == 2 ? 1.0F : 0.0F;
            float screenY = i >= 2 ? 1.0F : 0.0F;
            Optional<Vector3f> near = view.screenOn(screenX, screenY, origin.y);
            Optional<Vector3f> far = view.screenOn(screenX, screenY, origin.y - 8.0F);
            if (near.isEmpty() || far.isEmpty()) {
                return null;
            }
            Vector3f lineStart = far.get();
            Vector3f lineDir = new Vector3f(near.get()).sub(lineStart);
            float towards = lineDir.dot(normal);
            if (Math.abs(towards) < 1.0E-4F) {
                return null;
            }
            Vector3f hit = new Vector3f(lineDir)
                    .mul(new Vector3f(origin).sub(lineStart).dot(normal) / towards)
                    .add(lineStart)
                    .sub(origin);
            corners[i * 2] = hit.dot(across) / across.lengthSquared();
            corners[i * 2 + 1] = hit.dot(up) / up.lengthSquared();
        }
        return corners;
    }

    public static DiegesisPlusConfig.Side effectiveSide(ClientStation station) {
        if (station == null) {
            return null;
        }
        return resolveEffectiveSide(hasBookNode(station), supportsJei(station.type().id()));
    }

    private static DiegesisPlusConfig.Side resolveEffectiveSide(boolean hasBook, boolean canJei) {
        DiegesisPlusConfig.RecipeMode mode = DiegesisPlusConfig.effectiveRecipeMode();
        if (mode == DiegesisPlusConfig.RecipeMode.BOOK) {
            return hasBook ? DiegesisPlusConfig.BOOK_SIDE.get() : null;
        }
        if (mode == DiegesisPlusConfig.RecipeMode.JEI) {
            return hasRecipeViewer() && canJei ? DiegesisPlusConfig.Side.LEFT : null;
        }
        return null;
    }

    private static float configuredFraction() {
        return DiegesisPlusConfig.CAMERA_OFFSET.get() / 100.0F;
    }

    private static int clampedShiftPx(float fraction) {
        if (fraction <= 0.0F) {
            return 0;
        }
        int guiWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int maxShift = Math.max(0, guiWidth / 2 - 124);
        return Math.min(Math.round(guiWidth * fraction), maxShift);
    }

    private static double targetSignedFraction(ClientStation station) {
        int guiWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        if (station == null || guiWidth <= 0) {
            return 0.0;
        }
        DiegesisPlusConfig.Side side = effectiveSide(station);
        if (side == null) {
            return 0.0;
        }
        int px = clampedShiftPx(configuredFraction());
        if (px == 0) {
            return 0.0;
        }
        double frac = (double) px / guiWidth;
        return side == DiegesisPlusConfig.Side.LEFT ? frac : -frac;
    }

    private static double targetBookMirror(ClientStation station) {
        if (station == null
                || DiegesisPlusConfig.effectiveRecipeMode() != DiegesisPlusConfig.RecipeMode.BOOK
                || !hasBookNode(station)) {
            return 0.0;
        }
        return DiegesisPlusConfig.BOOK_SIDE.get() == DiegesisPlusConfig.Side.LEFT ? 1.0 : 0.0;
    }

    private static double stepSignedFraction(ClientStation station) {
        if (station == null) {
            lastShiftStationPos = null;
            currentSignedFraction = 0.0;
            currentBookMirror = 0.0;
            return 0.0;
        }
        double target = targetSignedFraction(station);
        double targetMirror = targetBookMirror(station);
        long now = Util.getNanos();
        if (lastShiftStationPos == null || !lastShiftStationPos.equals(station.pos())) {
            lastShiftStationPos = station.pos();
            currentSignedFraction = target;
            currentBookMirror = targetMirror;
            lastShiftNanos = now;
            return currentSignedFraction;
        }
        double dt = Math.min((now - lastShiftNanos) / 1.0e9, 0.05);
        lastShiftNanos = now;
        if (dt > 0.0) {
            double ease = 1.0 - Math.exp(-dt * 12.0);
            currentSignedFraction += (target - currentSignedFraction) * ease;
            if (Math.abs(target - currentSignedFraction) < 1.0E-4) {
                currentSignedFraction = target;
            }
            currentBookMirror += (targetMirror - currentBookMirror) * ease;
            if (Math.abs(targetMirror - currentBookMirror) < 1.0E-4) {
                currentBookMirror = targetMirror;
            }
        }
        return currentSignedFraction;
    }

    public static int hotbarTargetOffsetPx() {
        ClientStation station = FocusController.get().station();
        if (station == null) {
            return 0;
        }
        int guiWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return (int) Math.round(-targetSignedFraction(station) * guiWidth);
    }

    public static int hotbarCurrentOffsetPx() {
        ClientStation station = FocusController.get().station();
        if (station == null) {
            return 0;
        }
        int guiWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        double signed = lastShiftStationPos != null && lastShiftStationPos.equals(station.pos())
                ? currentSignedFraction
                : targetSignedFraction(station);
        if (Math.abs(signed) < 1.0E-5) {
            return 0;
        }
        return (int) Math.round(-signed * guiWidth * FocusController.get().arrival());
    }

    public static float predictedBlockShiftPx(StationView view) {
        if (view == null) {
            return 0.0F;
        }
        DiegesisPlusConfig.Side side = resolveEffectiveSide(view.node("book_open").isPresent(), supportsJei(view.type().id()));
        if (side == null) {
            return 0.0F;
        }
        int px = clampedShiftPx(configuredFraction());
        if (px == 0) {
            return 0.0F;
        }
        return side == DiegesisPlusConfig.Side.LEFT ? -px : px;
    }

    public static double cameraShiftBlocks(ClientStation station, CameraRig rig, Vec3 cameraPos) {
        if (station == null || rig == null) {
            return 0.0;
        }
        Window window = Minecraft.getInstance().getWindow();
        if (window.getGuiScaledWidth() <= 0 || window.getHeight() <= 0) {
            return 0.0;
        }

        double screenFraction = stepSignedFraction(station);
        if (Math.abs(screenFraction) < 1.0E-5) {
            return 0.0;
        }

        Vec3 approxTarget = Vec3.atLowerCornerWithOffset(station.pos(), 0.5, 0.85, 0.5);
        double distance = cameraPos.distanceTo(approxTarget);
        if (distance < 0.25) {
            return 0.0;
        }

        double aspect = (double) window.getWidth() / window.getHeight();
        double fov = rig.fov() > 0.0F ? rig.fov() : Minecraft.getInstance().options.fov().get();
        if (aspect < KEEP_WIDTH) {
            fov = Math.min(2.0 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(fov) / 2.0) * KEEP_WIDTH / aspect)), 170.0);
        }
        double halfWidth = distance * Math.tan(Math.toRadians(Mth.clamp(fov, 20.0, 150.0)) / 2.0) * aspect;
        return 2.0 * screenFraction * halfWidth;
    }
}

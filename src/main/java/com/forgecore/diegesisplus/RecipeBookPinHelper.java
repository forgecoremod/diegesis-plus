package com.forgecore.diegesisplus;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.Transform;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class RecipeBookPinHelper {
    private static final float BOOK_TOP_UNITS = 5.0F;
    private static final long HOVER_GRACE_NANOS = 80_000_000L;
    private static final long HINT_TTL_NANOS = 500_000_000L;
    private static final float UNITS_WIDE = 72.0F;
    private static final float SMOOTH_SCROLL_FLIP_TIME = 0.28F;
    private static final int MAX_QUERY_LEN = 50;

    private static final Map<Class<?>, BookAccess> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> USES_FILTERS = new ConcurrentHashMap<>();

    private static ItemStack hoverDish = ItemStack.EMPTY;
    private static boolean hoverReady;
    private static boolean hoverPinned;
    private static Vec3 hoverAnchorWorld;
    private static long hoverSeenNanos;
    private static boolean focusedBookTyping;

    private RecipeBookPinHelper() {
    }

    public static boolean isFocusedBookTyping() {
        return focusedBookTyping;
    }

    private static boolean isFocusedStation(StationView view) {
        return view != null && DiegesisClient.focusedStation()
                .map(focused -> focused.pos().equals(view.pos()))
                .orElse(false);
    }

    public static Object getPinned(Object book) {
        BookAccess access = access(book.getClass());
        return access == null ? null : access.getField(book, access.picked);
    }

    public static void prepareBookFrame(Object book, StationView view) {
        if (!isFocusedStation(view)) {
            CameraOffsetHelper.endBookFrame();
            return;
        }
        BookAccess access = access(book.getClass());
        if (access == null) {
            CameraOffsetHelper.beginBookFrame(view, 0.0F);
            return;
        }
        if (DiegesisPlusConfig.BOOK_INSTANT_OPEN.get()
                && access.getBoolean(book, access.wanted)
                && FocusController.get().arrival() > 0.25F) {
            access.setFloat(book, access.open, 1.0F);
            access.setFloat(book, access.lie, 0.0F);
            access.setBoolean(book, access.wasVisible, true);
        }
        CameraOffsetHelper.beginBookFrame(view, access.getFloat(book, access.open, 0.0F));
    }

    private static void applyBookOpenSpeed(Object book, BookAccess access, float dt) {
        boolean wanted = access.getBoolean(book, access.wanted);
        float arrival = FocusController.get().arrival();
        if (DiegesisPlusConfig.BOOK_INSTANT_OPEN.get()) {
            if (wanted && arrival > 0.25F) {
                access.setFloat(book, access.open, 1.0F);
                access.setFloat(book, access.lie, 0.0F);
            } else if (!wanted) {
                access.setFloat(book, access.open, 0.0F);
                if (access.getField(book, access.rest) != null) {
                    access.setFloat(book, access.lie, 1.0F);
                }
            }
            return;
        }

        DiegesisPlusConfig.TransitionMode mode = DiegesisPlusConfig.TRANSITION_MODE.get();
        if (mode == DiegesisPlusConfig.TransitionMode.NORMAL || dt <= 0.0F) {
            return;
        }
        float boost = mode == DiegesisPlusConfig.TransitionMode.INSTANT ? 4.0F : 1.3F;
        float open = access.getFloat(book, access.open, 0.0F);
        if (wanted && arrival >= 0.98F && open > 0.0F && open < 1.0F) {
            access.setFloat(book, access.open, Math.min(1.0F, open + (dt / 0.30F) * boost));
        } else if (!wanted && open > 0.0F) {
            access.setFloat(book, access.open, Math.max(0.0F, open - (dt / 0.30F) * boost));
        }
        if (access.lie != null && access.getField(book, access.rest) != null) {
            float lie = access.getFloat(book, access.lie, 0.0F);
            if (wanted && lie > 0.0F) {
                access.setFloat(book, access.lie, Math.max(0.0F, lie - (dt / 0.22F) * boost));
            } else if (!wanted && open <= 0.3F && lie < 1.0F) {
                access.setFloat(book, access.lie, Math.min(1.0F, lie + (dt / 0.22F) * boost));
            }
        }
    }

    public static boolean handleVanillaClick(Object book, Object entry) {
        if (!DiegesisPlusConfig.PINNED_RECIPES.get() || entry == null || Screen.hasShiftDown()) {
            return false;
        }
        BookAccess access = access(book.getClass());
        if (access == null || access.picked == null) {
            return false;
        }
        Object current = access.getField(book, access.picked);
        if (sameEntry(access, current, entry)) {
            return false;
        }
        access.setField(book, access.picked, entry);
        access.setField(book, access.previewed, null);
        saveVanillaPick(access, book, entry);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.4F, 0.3F));
        return true;
    }

    /**
     * Защита от резких прокруток: сдвигает ровно на 1 страницу и игнорирует
     * дальнейшие щелчки колесика, пока текущая страница полностью не перевернется.
     */
    public static boolean handleScroll(Object book, double amount) {
        if (!DiegesisPlusConfig.SMOOTH_BOOK_SCROLL.get()) {
            return false;
        }
        BookAccess access = access(book.getClass());
        if (access == null || access.turnMethod == null || amount == 0.0) {
            return false;
        }
        if (!access.getBoolean(book, access.wanted) || access.getFloat(book, access.open, 0.0F) < 1.0F) {
            return false;
        }
        if (access.getField(book, access.hold) != null) {
            return false;
        }
        float cx = access.getFloat(book, access.cursorX, -1.0F);
        float cy = access.getFloat(book, access.cursorY, -1.0F);
        if (cx >= UNITS_WIDE && cy >= 0.0F && access.getField(book, access.bar) != null) {
            return false;
        }
        if (cy < 0.0F && cx >= 0.0F && cx < UNITS_WIDE && !isSearching(book, access) && hasScrollingTabs(book, access)) {
            return false;
        }

        if (access.getFloat(book, access.flip, 1.0F) < 1.0F) {
            return true;
        }

        int way = amount > 0.0 ? -1 : 1;
        int before = access.getInt(book, access.page, 0);
        try {
            access.turnMethod.invoke(book, way, false);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
        if (access.getInt(book, access.page, 0) != before) {
            access.setFloat(book, access.flipTime, SMOOTH_SCROLL_FLIP_TIME);
        }
        return true;
    }

    public static boolean handleBookClick(Object book, StationView view, int button) {
        if (button != 0 && button != 1) {
            return false;
        }
        BookAccess access = access(book.getClass());
        if (access == null || !access.getBoolean(book, access.wanted) || access.getFloat(book, access.open, 0.0F) < 1.0F) {
            return false;
        }
        if (access.invokeBoolean(book, access.onRibbonMethod) || access.invokeBoolean(book, access.onNothingMethod)) {
            return false;
        }

        boolean overDish = access.getBoolean(book, access.overDish);
        ItemStack rightItem = ItemStack.EMPTY;
        boolean hasBookRecipe = false;

        if (access.hoveredSpot != null) {
            Object spot = access.getField(book, access.hoveredSpot);
            if (spot != null) {
                Object shownObj = access.getField(book, access.spotShown);
                if (shownObj instanceof ItemStack s && !s.isEmpty()) {
                    rightItem = s;
                    hasBookRecipe = access.getField(book, access.spotTarget) != null;
                }
            }
        } else if (access.hoveredDrawn != null) {
            Object drawn = access.getField(book, access.hoveredDrawn);
            if (drawn != null) {
                Object shownObj = access.getField(book, access.drawnShown);
                if (shownObj instanceof ItemStack s && !s.isEmpty()) {
                    rightItem = s;
                    hasBookRecipe = !overDish && access.getField(book, access.drawnTarget) != null;
                }
            }
        }

        if (overDish && rightItem.isEmpty()) {
            Object rightEntry = access.invoke(book, access.rightShownMethod);
            if (rightEntry != null) {
                rightItem = access.entryDish(rightEntry);
            }
        }

        if (rightItem.isEmpty()) {
            return false;
        }

        if (button == 0) {
            if (overDish || hasBookRecipe) {
                return false;
            }
            if (JeiBridge.showRecipes(rightItem)) {
                endTypingIfNeeded(book, access);
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
            return false;
        }

        endTypingIfNeeded(book, access);
        handleUsesClick(book, view, access, rightItem);
        return true;
    }

    private static void handleUsesClick(Object book, StationView view, BookAccess access, ItemStack stack) {
        ItemStack single = stack.copyWithCount(1);
        String rawTag = "@" + single.getHoverName().getString();
        String tag = rawTag.length() > MAX_QUERY_LEN ? rawTag.substring(0, MAX_QUERY_LEN) : rawTag;

        Object currentQueryObj = access.getField(book, access.query);
        String currentQuery = currentQueryObj instanceof String s ? s : "";
        boolean alreadyFiltered = tag.equals(currentQuery);
        boolean forceViewer = Screen.hasShiftDown() || alreadyFiltered;

        if (!forceViewer && access.hasBookMath && access.setQueryMethod != null) {
            Set<String> matchedKeys = findUsesInBook(book, access, single);
            Object rightEntry = access.invoke(book, access.rightShownMethod);
            Object currentKeyObj = rightEntry == null ? null : access.entryKey(rightEntry);
            String currentKey = currentKeyObj == null ? null : currentKeyObj.toString();

            boolean hasOtherRecipe = matchedKeys.size() > 1
                    || (matchedKeys.size() == 1 && (currentKey == null || !matchedKeys.contains(currentKey)));

            if (hasOtherRecipe || (!matchedKeys.isEmpty() && !JeiBridge.hasViewer())) {
                USES_FILTERS.put(tag, matchedKeys);
                if (!isSearching(book, access) && access.rememberPageMethod != null) {
                    access.invoke(book, access.rememberPageMethod);
                }
                try {
                    access.setQueryMethod.invoke(book, view, tag);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.15F, 0.45F));
                    return;
                } catch (ReflectiveOperationException ignored) {
                }
            }
        }

        if (JeiBridge.showUses(single)) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private static Set<String> findUsesInBook(Object book, BookAccess access, ItemStack stack) {
        Set<String> result = new HashSet<>();
        Object makesObj = access.getField(book, access.makes);
        if (!(makesObj instanceof Map<?, ?> makesMap)) {
            return result;
        }
        for (Object value : makesMap.values()) {
            if (!(value instanceof Collection<?> pages)) {
                continue;
            }
            for (Object page : pages) {
                if (page == null) {
                    continue;
                }
                List<Ingredient> ingredients = access.pageIngredients(page);
                for (Ingredient ingredient : ingredients) {
                    if (ingredient != null && ingredient.test(stack)) {
                        Object key = access.pageKey(page);
                        if (key != null) {
                            result.add(key.toString());
                        }
                        break;
                    }
                }
            }
        }
        return result;
    }

    public static Boolean matchUsesQuery(String query, String key) {
        if (query == null || !query.startsWith("@")) {
            return null;
        }
        Set<String> allowed = USES_FILTERS.get(query);
        if (allowed == null) {
            return false;
        }
        return key != null && allowed.contains(key);
    }

    private static boolean isSearching(Object book, BookAccess access) {
        if (access.getBoolean(book, access.typing)) {
            return true;
        }
        Object q = access.getField(book, access.query);
        return q instanceof String s && !s.isEmpty();
    }

    private static void endTypingIfNeeded(Object book, BookAccess access) {
        if (access.getBoolean(book, access.typing) && access.setTypingMethod != null) {
            try {
                access.setTypingMethod.invoke(book, false);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    private static boolean hasScrollingTabs(Object book, BookAccess access) {
        if (access.tabs == null || access.bar == null) {
            return false;
        }
        Object tabsObj = access.getField(book, access.tabs);
        return tabsObj instanceof List<?> list && list.size() > 4;
    }

    @SuppressWarnings("unchecked")
    private static void saveVanillaPick(BookAccess access, Object book, Object entry) {
        if (access.picksMap == null || access.memoryKey == null) {
            return;
        }
        try {
            Object key = access.entryKey(entry);
            Object mapObj = access.picksMap.get(null);
            Object memKey = access.memoryKey.invoke(book);
            if (key != null && memKey instanceof String s && mapObj instanceof Map<?, ?>) {
                ((Map<String, Object>) mapObj).put(s, key);
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static boolean sameEntry(BookAccess access, Object a, Object b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        Object keyA = access.entryKey(a);
        Object keyB = access.entryKey(b);
        return keyA != null && keyA.equals(keyB);
    }

    public static void updateHover(Object book, StationView view, float dt, boolean suppressCursorTip) {
        if (!isFocusedStation(view)) {
            return;
        }
        BookAccess access = access(book.getClass());
        if (access == null) {
            return;
        }
        applyBookOpenSpeed(book, access, dt);
        focusedBookTyping = access.getBoolean(book, access.typing);

        if (!DiegesisPlusConfig.PINNED_RECIPES.get()) {
            clearHover();
            return;
        }
        access.setField(book, access.previewed, null);

        boolean wanted = access.getBoolean(book, access.wanted);
        float open = access.getFloat(book, access.open, 0.0F);
        NodeView node = view.node("book_open").orElse(null);

        if (!wanted || open < 0.98F || node == null || !node.isVisible()) {
            clearHover();
            return;
        }

        Object hovered = access.getField(book, access.hovered);
        if (hovered == null) {
            if (!hoverDish.isEmpty() && Util.getNanos() - hoverSeenNanos > HOVER_GRACE_NANOS) {
                clearHover();
            }
            return;
        }

        ItemStack dish = access.entryDish(hovered);
        if (dish.isEmpty()) {
            clearHover();
            return;
        }

        Object picked = access.getField(book, access.picked);
        float shownSize = access.getFloat(book, access.shownSize, 1.0F);
        float grown = access.getFloat(book, access.grown, 1.0F);

        hoverDish = dish.copy();
        hoverReady = access.entryReady(hovered);
        hoverPinned = sameEntry(access, hovered, picked);
        hoverAnchorWorld = bookTopWorld(view, node, shownSize * grown);
        hoverSeenNanos = Util.getNanos();

        if (suppressCursorTip && !Screen.hasShiftDown()) {
            node.setTooltip(Component.empty());
            access.setField(book, access.tip, Component.empty());
        }
    }

    private static Vec3 bookTopWorld(StationView view, NodeView node, float scale) {
        Transform own = node.definition().transform();
        Quaternionf turn = Transform.toQuaternion(own.rotation(), new Quaternionf());
        CameraOffsetHelper.applyBookMirrorToQuaternion(view, node, turn);
        float base = own.scale().x();
        Vector3f up = turn.transform(new Vector3f(0.0F, 0.0F, base)).mul(BOOK_TOP_UNITS * scale);
        Vector3f topScene = node.scenePosition().add(up);
        return view.toWorld(topScene.x, topScene.y, topScene.z);
    }

    public static void clearHover() {
        hoverDish = ItemStack.EMPTY;
        hoverAnchorWorld = null;
    }

    public static void onFocusScreenClosed() {
        clearHover();
        focusedBookTyping = false;
    }

    public static void renderHoverHint(GuiGraphics graphics, int screenWidth, int screenHeight) {
        if (!DiegesisPlusConfig.PINNED_RECIPES.get()
                || !DiegesisClient.isFocused()
                || hoverDish.isEmpty()
                || hoverAnchorWorld == null) {
            return;
        }
        if (Util.getNanos() - hoverSeenNanos > HINT_TTL_NANOS) {
            clearHover();
            return;
        }
        Optional<Vector2f> projected = DiegesisClient.toScreen(hoverAnchorWorld);
        if (projected.isEmpty()) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        Component title = hoverDish.getCount() > 1
                ? hoverDish.getHoverName().copy().append(" x" + hoverDish.getCount())
                : hoverDish.getHoverName();
        Component subtitle = hoverPinned
                ? Component.translatable("hint.diegesisplus.pinned_craft")
                : Component.translatable(hoverReady ? "hint.diegesisplus.ready_pin" : "hint.diegesisplus.click_pin");
        int subColor = hoverReady ? 0xFF7CE87C : 0xFFA0A0A0;

        int textW = Math.max(font.width(title), font.width(subtitle));
        int contentW = 20 + textW;
        int contentH = 19;

        int x = Mth.clamp(Math.round(projected.get().x - contentW / 2.0F), 8, Math.max(8, screenWidth - contentW - 8));
        int y = Mth.clamp(Math.round(projected.get().y - contentH - 8.0F), 8, Math.max(8, screenHeight - contentH - 8));

        graphics.drawManaged(() -> TooltipRenderUtil.renderTooltipBackground(graphics, x, y, contentW, contentH, 380));

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 390.0F);
        graphics.renderFakeItem(hoverDish, x, y + 1);
        graphics.drawString(font, title, x + 20, y + 1, 0xFFFFFF, true);
        graphics.drawString(font, subtitle, x + 20, y + 11, subColor, true);
        graphics.pose().popPose();
    }

    private static BookAccess access(Class<?> bookClass) {
        return CACHE.computeIfAbsent(bookClass, BookAccess::new);
    }

    private static final class BookAccess {
        final Field picked;
        final Field hovered;
        final Field previewed;
        final Field open;
        final Field wanted;
        final Field lie;
        final Field rest;
        final Field wasVisible;
        final Field shownSize;
        final Field grown;
        final Field tip;
        final Field picksMap;
        final Field flip;
        final Field flipTime;
        final Field page;
        final Field hold;
        final Field cursorX;
        final Field cursorY;
        final Field bar;
        final Field tabs;
        final Field typing;
        final Field query;
        final Field overDish;
        final Field hoveredSpot;
        final Field spotShown;
        final Field spotTarget;
        final Field hoveredDrawn;
        final Field drawnShown;
        final Field drawnTarget;
        final Field makes;

        final Method memoryKey;
        final Method turnMethod;
        final Method setQueryMethod;
        final Method setTypingMethod;
        final Method rememberPageMethod;
        final Method rightShownMethod;
        final Method onRibbonMethod;
        final Method onNothingMethod;
        final boolean hasBookMath;

        private Method dishMethod;
        private Method readyMethod;
        private Method pageMethod;
        private Method pageKeyMethod;
        private Method pageIngredientsMethod;

        BookAccess(Class<?> cls) {
            picked = findField(cls, "picked");
            hovered = findField(cls, "hovered");
            previewed = findField(cls, "previewed");
            open = findField(cls, "open");
            wanted = findField(cls, "wanted");
            lie = findField(cls, "lie");
            rest = findField(cls, "rest");
            wasVisible = findField(cls, "wasVisible");
            shownSize = findField(cls, "shownSize");
            grown = findField(cls, "grown");
            tip = findField(cls, "tip");
            picksMap = findField(cls, "PICKS");
            flip = findField(cls, "flip");
            flipTime = findField(cls, "flipTime");
            page = findField(cls, "page");
            hold = findField(cls, "hold");
            cursorX = findField(cls, "cursorX");
            cursorY = findField(cls, "cursorY");
            bar = findField(cls, "bar");
            tabs = findField(cls, "tabs");
            typing = findField(cls, "typing");
            query = findField(cls, "query");
            overDish = findField(cls, "overDish");
            hoveredSpot = findField(cls, "hoveredSpot");
            spotShown = findField(cls, "spotShown");
            spotTarget = findField(cls, "spotTarget");
            hoveredDrawn = findField(cls, "hoveredDrawn");
            drawnShown = findField(cls, "drawnShown");
            drawnTarget = findField(cls, "drawnTarget");
            makes = findField(cls, "makes");

            memoryKey = findMethod(cls, "memoryKey");
            turnMethod = findMethod(cls, "turn", int.class, boolean.class);
            setQueryMethod = findMethod(cls, "setQuery", StationView.class, String.class);
            setTypingMethod = findMethod(cls, "setTyping", boolean.class);
            rememberPageMethod = findMethod(cls, "rememberPage");
            rightShownMethod = findMethod(cls, "rightShown");
            onRibbonMethod = findMethod(cls, "onRibbon");
            onNothingMethod = findMethod(cls, "onNothing");
            hasBookMath = detectBookMath(cls);
        }

        private static boolean detectBookMath(Class<?> bookClass) {
            String pkg = bookClass.getPackageName();
            int dot = pkg.lastIndexOf('.');
            if (dot <= 0) {
                return false;
            }
            String parentPkg = pkg.substring(0, dot);
            try {
                Class<?> math = Class.forName(parentPkg + ".BookMath");
                math.getDeclaredMethod("matches", String.class, String.class, String.class);
                return true;
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        private static Field findField(Class<?> cls, String name) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
            try {
                Method m = cls.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        Object getField(Object target, Field field) {
            if (field == null) {
                return null;
            }
            try {
                return field.get(target);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        void setField(Object target, Field field, Object value) {
            if (field == null) {
                return;
            }
            try {
                field.set(target, value);
            } catch (ReflectiveOperationException ignored) {
            }
        }

        boolean getBoolean(Object target, Field field) {
            if (field == null) {
                return false;
            }
            try {
                return field.getBoolean(target);
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        void setBoolean(Object target, Field field, boolean value) {
            if (field == null) {
                return;
            }
            try {
                field.setBoolean(target, value);
            } catch (ReflectiveOperationException ignored) {
            }
        }

        int getInt(Object target, Field field, int fallback) {
            if (field == null) {
                return fallback;
            }
            try {
                return field.getInt(target);
            } catch (ReflectiveOperationException ignored) {
                return fallback;
            }
        }

        float getFloat(Object target, Field field, float fallback) {
            if (field == null) {
                return fallback;
            }
            try {
                return field.getFloat(target);
            } catch (ReflectiveOperationException ignored) {
                return fallback;
            }
        }

        void setFloat(Object target, Field field, float value) {
            if (field == null) {
                return;
            }
            try {
                field.setFloat(target, value);
            } catch (ReflectiveOperationException ignored) {
            }
        }

        Object invoke(Object target, Method method) {
            if (method == null) {
                return null;
            }
            try {
                return method.invoke(target);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        boolean invokeBoolean(Object target, Method method) {
            return Boolean.TRUE.equals(invoke(target, method));
        }

        ItemStack entryDish(Object entry) {
            if (dishMethod == null) {
                dishMethod = findMethod(entry.getClass(), "dish");
            }
            if (dishMethod == null) {
                return ItemStack.EMPTY;
            }
            try {
                Object result = dishMethod.invoke(entry);
                return result instanceof ItemStack stack ? stack : ItemStack.EMPTY;
            } catch (ReflectiveOperationException ignored) {
                return ItemStack.EMPTY;
            }
        }

        boolean entryReady(Object entry) {
            if (readyMethod == null) {
                readyMethod = findMethod(entry.getClass(), "isReady");
            }
            if (readyMethod == null) {
                return false;
            }
            try {
                return Boolean.TRUE.equals(readyMethod.invoke(entry));
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        Object entryKey(Object entry) {
            if (pageMethod == null) {
                pageMethod = findMethod(entry.getClass(), "page");
            }
            if (pageMethod == null) {
                return null;
            }
            try {
                Object page = pageMethod.invoke(entry);
                return page == null ? null : pageKey(page);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        Object pageKey(Object page) {
            if (pageKeyMethod == null) {
                pageKeyMethod = findMethod(page.getClass(), "key");
            }
            if (pageKeyMethod == null) {
                return null;
            }
            try {
                return pageKeyMethod.invoke(page);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        @SuppressWarnings("unchecked")
        List<Ingredient> pageIngredients(Object page) {
            if (pageIngredientsMethod == null) {
                pageIngredientsMethod = findMethod(page.getClass(), "ingredients");
            }
            if (pageIngredientsMethod == null) {
                return List.of();
            }
            try {
                Object result = pageIngredientsMethod.invoke(page);
                return result instanceof List<?> list ? (List<Ingredient>) list : List.of();
            } catch (ReflectiveOperationException ignored) {
                return List.of();
            }
        }
    }
}

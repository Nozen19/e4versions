package link.e4all;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;

public final class ScreenWidgetHelper {
    private ScreenWidgetHelper() {}

    private static final String[] ADD_WIDGET_NAMES = {
            "addRenderableWidget",
            "addDrawableChild",
            "method_37063",
            "m_142416_",
            "addButton",
            "method_25411",
            "m_96587_"
    };

    public static Component getOnlineModeButtonText() {
        boolean offlineMode = Config.INSTANCE.offlineMode.value();
        boolean uuidFixer = Config.INSTANCE.uuidFixer.value();
        return getOnlineModeButtonText(offlineMode, uuidFixer);
    }

    public static Component getOnlineModeButtonText(boolean offlineMode) {
        return getOnlineModeButtonText(offlineMode, Config.INSTANCE.uuidFixer.value());
    }

    public static Component getOnlineModeButtonText(boolean offlineMode, boolean uuidFixer) {
        String stateKey = !offlineMode
                ? "text.e4all_minecraft.onlineModeTrue"
                : (uuidFixer ? "text.e4all_minecraft.onlineModeFalseUuidFix" : "text.e4all_minecraft.onlineModeFalse");
        return Mirror.translatable("text.e4all_minecraft.onlineMode")
                .copy()
                .append(Mirror.translatable(stateKey));
    }

    public static void cycleOnlineModeState() {
        boolean offline = Config.INSTANCE.offlineMode.value();
        boolean uuidFixer = Config.INSTANCE.uuidFixer.value();
        if (!offline) {
            Config.INSTANCE.offlineMode.setValue(true, true);
            Config.INSTANCE.uuidFixer.setValue(false, true);
        } else if (!uuidFixer) {
            Config.INSTANCE.offlineMode.setValue(true, true);
            Config.INSTANCE.uuidFixer.setValue(true, true);
        } else {
            Config.INSTANCE.offlineMode.setValue(false, true);
            Config.INSTANCE.uuidFixer.setValue(false, true);
        }
        try {
            link.e4all.translate.ViaTranslationServer.get().restartIfRunning();
        } catch (Throwable ignored) {}
    }

    public static Component getTunnelModeButtonText() {
        String mode = normalizeTunnelMode(Config.INSTANCE.vanillaTunnelMode.value());
        String key;
        switch (mode) {
            case "playit":
                key = "text.e4all_minecraft.tunnelModePlayit";
                break;
            case "bore":
                key = "text.e4all_minecraft.tunnelModeBore";
                break;
            case "pinggy":
                key = "text.e4all_minecraft.tunnelModePinggy";
                break;
            case "serveo":
                key = "text.e4all_minecraft.tunnelModeServeo";
                break;
            case "direct":
                key = "text.e4all_minecraft.tunnelModeDirect";
                break;
            case "off":
                key = "text.e4all_minecraft.tunnelModeOff";
                break;
            default:
                key = "text.e4all_minecraft.tunnelModeAuto";
                break;
        }
        return Mirror.translatable("text.e4all_minecraft.tunnelMode")
                .copy()
                .append(Mirror.translatable(key));
    }

    private static String normalizeTunnelMode(String mode) {
        if (mode == null) {
            return "auto";
        }
        String normalized = mode.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.equals("playit") || normalized.equals("bore") || normalized.equals("pinggy")
                || normalized.equals("serveo") || normalized.equals("direct") || normalized.equals("off")) {
            return normalized;
        }
        return "auto";
    }

    public static void cycleTunnelModeState() {
        String next;
        switch (normalizeTunnelMode(Config.INSTANCE.vanillaTunnelMode.value())) {
            case "auto":
                next = "playit";
                break;
            case "playit":
                next = "bore";
                break;
            case "bore":
                next = "pinggy";
                break;
            case "pinggy":
                next = "serveo";
                break;
            case "serveo":
                next = "direct";
                break;
            case "direct":
                next = "off";
                break;
            default:
                next = "auto";
                break;
        }
        Config.INSTANCE.vanillaTunnelMode.setValue(next, true);
    }

    private static int[] rowYs(Screen screen) {
        EditBox portField = null;
        for (var child : screen.children()) {
            if (child instanceof EditBox editBox) {
                portField = editBox;
                break;
            }
        }
        if (portField != null) {
            return lanScreenRows(screen, portField);
        }
        // Server Settings, Online Mode and Tunnel Mode are stacked in three rows.
        // Squeeze the stack upward when the window is too short for all three rows.
        int base = screen.height - 75 - 48;
        int bottom = screen.height - 20 - 28;
        int tunnelY = Math.min(base + 48, bottom);
        int onlineY = Math.min(base + 24, tunnelY - 24);
        int settingsY = Math.min(base, onlineY - 24);
        return new int[]{
                Math.max(4, settingsY),
                Math.max(4, onlineY),
                Math.max(4, tunnelY),
                20
        };
    }

    private static int[] lanScreenRows(Screen screen, EditBox portField) {
        int portTop = portField.getY();
        int portBottom = portTop + portField.getHeight();
        int startTop = screen.height - 28;

        // Three full-size rows below the port field fit with normal spacing.
        int bottomRowY = Math.min(portBottom + 6 + 48, startTop - 20);
        int onlineY = bottomRowY - 24;
        int settingsY = onlineY - 24;
        if (settingsY >= portBottom + 2) {
            return new int[]{
                    Math.max(4, settingsY),
                    Math.max(4, onlineY),
                    Math.max(4, bottomRowY),
                    20
            };
        }

        // Window is short: Server Settings goes in the free row above the port
        // number label (the vanilla label is drawn at portTop - 18). Online Mode
        // and Tunnel Mode go below the port field and shrink when needed so they
        // never cover the label, the port field or the Start LAN World buttons.
        int availableBelow = startTop - portBottom;
        int rowH = 20;
        int onlineBelowY;
        int tunnelBelowY;
        if (availableBelow >= 50) {
            onlineBelowY = portBottom + 6;
            tunnelBelowY = onlineBelowY + 24;
        } else if (availableBelow >= 42) {
            onlineBelowY = portBottom;
            tunnelBelowY = onlineBelowY + 20 + Math.min(4, availableBelow - 40);
        } else {
            rowH = Math.max(4, (availableBelow - 2) / 2);
            int gap = Math.max(0, availableBelow - rowH * 2);
            onlineBelowY = portBottom;
            tunnelBelowY = onlineBelowY + rowH + gap;
        }
        settingsY = portTop - 20 - rowH;
        return new int[]{
                Math.max(4, settingsY),
                Math.max(4, onlineBelowY),
                Math.max(4, tunnelBelowY),
                rowH
        };
    }

    private static void setButtonHeight(Button button, int height) {
        if (button.getHeight() == height) {
            return;
        }
        try {
            button.setHeight(height);
            return;
        } catch (Throwable ignored) {
            // Minecraft before 1.20.2 has no setHeight method.
        }
        Class<?> type = button.getClass();
        while (type != null && type != Object.class) {
            for (String name : new String[]{"height", "field_22759", "f_93619_"}) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField(name);
                    if (field.getType() != int.class) {
                        continue;
                    }
                    field.setAccessible(true);
                    field.setInt(button, height);
                    return;
                } catch (NoSuchFieldException ignored) {
                } catch (Throwable e) {
                    E4allClient.LOGGER.warn("e4all: could not resize button to " + height + " px", e);
                    return;
                }
            }
            type = type.getSuperclass();
        }
    }

    public static Object updateOrCreateOnlineModeButton(Screen screen, Object currentButton, String screenName) {
        try {
            int buttonW = 200;
            int centerX = screen.width / 2 - buttonW / 2;
            int[] rows = rowYs(screen);
            int y = rows[1];
            int buttonH = rows[3];

            if (currentButton instanceof Button b && screen.children().contains(b)) {
                b.setX(centerX);
                b.setY(y);
                b.setWidth(buttonW);
                setButtonHeight(b, buttonH);
                b.setMessage(getOnlineModeButtonText());
                applyOnlineModeTooltip(b);
                return b;
            }

            Button button = Button.builder(getOnlineModeButtonText(), b -> {
                cycleOnlineModeState();
                b.setMessage(getOnlineModeButtonText());
                applyOnlineModeTooltip(b);
            }).bounds(centerX, y, buttonW, buttonH).build();
            applyOnlineModeTooltip(button);

            addWidget(screen, button);
            return button;
        } catch (Throwable e) {
            E4allClient.LOGGER.warn("Failed to add Online Mode button to " + screenName, e);
        }
        return currentButton;
    }

    public static Object updateOrCreateTunnelModeButton(Screen screen, Object currentButton, String screenName) {
        try {
            int buttonW = 200;
            int centerX = screen.width / 2 - buttonW / 2;
            int[] rows = rowYs(screen);
            int y = rows[2];
            int buttonH = rows[3];

            if (currentButton instanceof Button b && screen.children().contains(b)) {
                b.setX(centerX);
                b.setY(y);
                b.setWidth(buttonW);
                setButtonHeight(b, buttonH);
                b.setMessage(getTunnelModeButtonText());
                return b;
            }

            Button button = Button.builder(getTunnelModeButtonText(), b -> {
                cycleTunnelModeState();
                b.setMessage(getTunnelModeButtonText());
            }).bounds(centerX, y, buttonW, buttonH).build();

            addWidget(screen, button);
            return button;
        } catch (Throwable e) {
            E4allClient.LOGGER.warn("Failed to add Tunnel Mode button to " + screenName, e);
        }
        return currentButton;
    }

    private static final ClassValue<Method> ADD_WIDGET_METHOD = new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> screenClass) {
            Class<?> current = screenClass;
            while (current != null && current != Object.class) {
                for (String name : ADD_WIDGET_NAMES) {
                    for (Method method : current.getDeclaredMethods()) {
                        if (method.getName().equals(name)
                                && method.getParameterCount() == 1
                                && method.getParameterTypes()[0].isAssignableFrom(Button.class)) {
                            method.setAccessible(true);
                            return method;
                        }
                    }
                }
                current = current.getSuperclass();
            }
            return null;
        }
    };

    private static final class TooltipSupport {
        static final Method CREATE_METHOD;
        static final Method SET_TOOLTIP_METHOD;

        static {
            Method create = null;
            Method set = null;
            try {
                Class<?> tooltipCls = Class.forName("net.minecraft.client.gui.components.Tooltip");
                create = tooltipCls.getMethod("create", Component.class);
                set = Button.class.getMethod("setTooltip", tooltipCls);
            } catch (Throwable ignored) {
            }
            CREATE_METHOD = create;
            SET_TOOLTIP_METHOD = set;
        }
    }

    public static void applyOnlineModeTooltip(Button button) {
        if (button == null || TooltipSupport.CREATE_METHOD == null || TooltipSupport.SET_TOOLTIP_METHOD == null) {
            return;
        }
        try {
            boolean offline = Config.INSTANCE.offlineMode.value();
            boolean uuidFixer = Config.INSTANCE.uuidFixer.value();
            String key = !offline
                    ? "text.e4all_minecraft.onlineMode.tooltip.online"
                    : (uuidFixer ? "text.e4all_minecraft.onlineMode.tooltip.uuidFix" : "text.e4all_minecraft.onlineMode.tooltip");
            Object tooltip = TooltipSupport.CREATE_METHOD.invoke(null, Mirror.translatable(key));
            TooltipSupport.SET_TOOLTIP_METHOD.invoke(button, tooltip);
        } catch (Throwable ignored) {
        }
    }

    public static Object updateOrCreateJoinButton(Screen screen, Object currentButton) {
        try {
            int buttonW = 104, buttonH = 20;
            int x = screen.width - buttonW - 8;
            int y = 8;

            if (currentButton instanceof Button b && screen.children().contains(b)) {
                b.setX(x);
                b.setY(y);
                b.setWidth(buttonW);
                return b;
            }

            Button button = Button.builder(Mirror.translatable("text.e4all_minecraft.servers.button.open"), b -> {
                setScreen(new link.e4all.servers.E4AllServersScreen(screen));
            }).bounds(x, y, buttonW, buttonH).build();

            addWidget(screen, button);
            return button;
        } catch (Throwable e) {
            E4allClient.LOGGER.warn("Failed to add E4All Servers button to Multiplayer screen", e);
        }
        return currentButton;
    }

    public static Object updateOrCreateServerSettingsButton(Screen screen, Object currentButton, String screenName) {
        try {
            int buttonW = 200;
            int centerX = screen.width / 2 - buttonW / 2;
            int[] rows = rowYs(screen);
            int y = rows[0];
            int buttonH = rows[3];
            int x = centerX;

            if (currentButton instanceof Button b && screen.children().contains(b)) {
                b.setX(x);
                b.setY(y);
                b.setWidth(buttonW);
                setButtonHeight(b, buttonH);
                return b;
            }

            Button button = Button.builder(Mirror.translatable("text.e4all_minecraft.servers.button.settings"), b -> {
                setScreen(new link.e4all.servers.HostSettingsScreen(screen));
            }).bounds(x, y, buttonW, buttonH).build();

            addWidget(screen, button);
            return button;
        } catch (Throwable e) {
            E4allClient.LOGGER.warn("Failed to add E4All Server Settings button to " + screenName, e);
        }
        return currentButton;
    }

    public static void setScreen(Screen screen) {
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null) {
                return;
            }
            for (String methodName : new String[]{"setScreen", "method_1507", "m_91152_"}) {
                try {
                    Method m = mc.getClass().getMethod(methodName, Screen.class);
                    m.invoke(mc, screen);
                    return;
                } catch (NoSuchMethodException ignored) {
                }
            }
            try {
                java.lang.reflect.Field guiField = mc.getClass().getField("gui");
                Object gui = guiField.get(mc);
                if (gui != null) {
                    Method m = gui.getClass().getMethod("setScreen", Screen.class);
                    m.invoke(gui, screen);
                    return;
                }
            } catch (NoSuchFieldException | NoSuchMethodException ignored) {
            }
            try {
                Method m = mc.getClass().getMethod("setScreenAndShow", Screen.class);
                m.invoke(mc, screen);
            } catch (NoSuchMethodException ignored) {
                E4allClient.LOGGER.warn("e4all: could not find a compatible setScreen method on Minecraft");
            }
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4all: failed to open screen {}", screen, t);
        }
    }

    private static void addWidget(Screen screen, Button widget) {
        if (screen == null || widget == null) return;
        Method method = ADD_WIDGET_METHOD.get(screen.getClass());
        if (method == null) return;
        try {
            method.invoke(screen, widget);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }
}

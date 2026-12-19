import java.util.List;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;
import org.teavm.jso.browser.Window;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.events.Event;
import org.teavm.jso.dom.events.KeyboardEvent;
import org.teavm.jso.dom.events.MouseEvent;
import org.teavm.jso.dom.html.HTMLButtonElement;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLElement;
import org.teavm.jso.dom.html.HTMLInputElement;
import org.teavm.jso.dom.html.HTMLSelectElement;
import org.teavm.jso.dom.html.TextRectangle;

/**
 * Browser adapter for Tavla Studio, compiled from Java to JavaScript by
 * TeaVM. It is the web counterpart of GameFrame + BoardPanel + the desktop
 * pages: it draws the board on a canvas, reads pointer and keyboard input,
 * runs timers and drives the same screens as the Windows game (menu bar,
 * player cards, main menu, New Game, Settings, Learn to Play, About Us).
 * Every rule, AI decision, undo, hint and result comes from the shared
 * TavlaMatch / GameRules / computer classes, which are the same Java
 * source files as the desktop game.
 */
public class WebMain {
    private static final HTMLDocument doc = HTMLDocument.current();
    private static final TavlaMatch match = new TavlaMatch();
    private static HTMLCanvasElement canvas;
    private static CanvasRenderingContext2D ctx;
    private static int cssWidth;
    private static int cssHeight;

    // applied settings (saved in localStorage; the theme key is shared with the landing page)
    private static int themeIndex;
    private static final int[][] accents = new int[ThemePalette.count()][];
    private static boolean hints = true;
    private static boolean animation = true;
    private static boolean larger;

    // game view state
    private static int selected = -2;
    private static Move hintMove;
    private static boolean animating;
    private static Move animMove;
    private static int animSide;
    private static double animProgress;
    private static int generation;
    private static int delayScale = 100;
    private static Turn aiTurn;
    private static int aiIndex;
    private static String resultShownFor;
    private static boolean gameStarted;

    // screens
    private static final String GAME = "game";
    private static String screen = GAME;
    private static boolean pageFromGame;
    private static Runnable pendingNavigation;
    private static String openMenu;
    private static Runnable[] askActions;
    private static int askCancel;
    private static HTMLElement returnFocus;

    // settings page draft
    private static final String[] TABS = {"Appearance", "Highlights", "Gameplay", "Display & Accessibility"};
    private static int settingsTab;
    private static int dTheme;
    private static int[][] dAccents = new int[ThemePalette.count()][];
    private static boolean dHints;
    private static boolean dAnimation;
    private static boolean dLarger;

    private static final String[] MENUS = {"game", "appearance", "options", "help"};
    private static final TavlaMatch sample = new TavlaMatch();

    public static void main(String[] args) {
        String search = Window.current().getLocation().getSearch();
        if (search != null && search.indexOf("selftest=1") >= 0) {
            runSelfTest();
        }
        if (search != null && search.indexOf("fast=1") >= 0) {
            delayScale = 3;
        }
        canvas = (HTMLCanvasElement) doc.getElementById("board");
        ctx = (CanvasRenderingContext2D) canvas.getContext("2d");
        // sample position for previews and the Learn diagram: White's demo 3-1
        sample.newGame("Ayse", "Emre", false, TavlaMatch.MEDIUM, true, GameState.WHITE);
        loadSettings();
        bindControls();
        el("loading").setAttribute("hidden", "");
        el("app").removeAttribute("hidden");
        if (search != null && search.indexOf("demo=1") >= 0) {
            input("demo").setChecked(true);
        }
        refresh();
        // Size the canvas only after the layout is visible (a hidden
        // container reports a width of 0).
        resize();
        Window.current().addEventListener("resize", e -> resize());
        Window.current().addEventListener("orientationchange", e -> resize());
        showMainMenu();
    }

    // ----- small DOM helpers ----------------------------------------------

    private static HTMLElement el(String id) {
        return doc.getElementById(id);
    }

    private static HTMLInputElement input(String id) {
        return (HTMLInputElement) doc.getElementById(id);
    }

    private static HTMLButtonElement button(String id) {
        return (HTMLButtonElement) doc.getElementById(id);
    }

    private static void onClick(String id, Runnable action) {
        el(id).addEventListener("click", e -> action.run());
    }

    private static void show(String id, boolean visible) {
        if (visible) el(id).removeAttribute("hidden");
        else el(id).setAttribute("hidden", "");
    }

    private static boolean visible(String id) {
        return !isHidden(el(id));
    }

    @JSBody(params = {"e"}, script = "return !!e.hidden;")
    private static native boolean isHidden(HTMLElement e);

    @JSBody(params = {"e", "c", "on"}, script = "e.classList.toggle(c, !!on);")
    private static native void toggle(HTMLElement e, String cls, boolean on);

    @JSBody(params = {"e", "on"}, script = "e.inert = !!on;")
    private static native void setInert(HTMLElement e, boolean on);

    @JSBody(params = {"t", "sel"}, script = "return !!(t && t.closest && t.closest(sel));")
    private static native boolean inside(JSObject target, String selector);

    @JSBody(params = {"q"}, script = "return !!(window.matchMedia && window.matchMedia(q).matches);")
    private static native boolean media(String query);

    @JSBody(params = {"key"}, script = "try { return window.localStorage.getItem(key); } catch (e) { return null; }")
    private static native String loadItem(String key);

    @JSBody(params = {"key", "value"}, script = "try { window.localStorage.setItem(key, value); return true; } catch (e) { return false; }")
    private static native boolean saveItem(String key, String value);

    @JSBody(params = {"text"}, script = "console.log(text);")
    private static native void log(String text);

    @JSBody(script = "return document.activeElement;")
    private static native HTMLElement activeElement();

    private static String rgb(int[] c) {
        return "rgb(" + c[0] + "," + c[1] + "," + c[2] + ")";
    }

    private static String rgba(int[] c, double a) {
        return "rgba(" + c[0] + "," + c[1] + "," + c[2] + "," + a + ")";
    }

    private static String hex(int[] c) {
        String digits = "0123456789ABCDEF";
        StringBuilder b = new StringBuilder("#");
        for (int i = 0; i < 3; i++) {
            b.append(digits.charAt((c[i] >> 4) & 15)).append(digits.charAt(c[i] & 15));
        }
        return b.toString();
    }

    private static int[] readableOn(int[] background) {
        return ThemePalette.brightness(background) > 140 ? new int[]{40, 28, 20} : new int[]{250, 245, 235};
    }

    private static int[] effectiveAccent(int[][] set, int theme) {
        return set[theme] != null ? set[theme] : ThemePalette.rgb(theme, ThemePalette.ACCENT);
    }

    // ----- settings ---------------------------------------------------------

    private static void loadSettings() {
        themeIndex = parse(loadItem("tavla.theme.v1"), 0);
        if (themeIndex < 0 || themeIndex >= ThemePalette.count()) themeIndex = 0;
        for (int i = 0; i < accents.length; i++) {
            String v = loadItem("tavla.accent." + i);
            if (v != null && v.length() > 0) {
                int rgb = parse(v, -1);
                if (rgb >= 0) accents[i] = new int[]{(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255};
            }
        }
        hints = !"0".equals(loadItem("tavla.hints"));
        animation = !"0".equals(loadItem("tavla.animation"));
        larger = "1".equals(loadItem("tavla.larger"));
        applyAppearance();
    }

    private static int parse(String text, int fallback) {
        if (text == null) return fallback;
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Saves the applied settings; false when the browser refuses storage. */
    private static boolean saveSettings() {
        boolean ok = saveItem("tavla.theme.v1", String.valueOf(themeIndex));
        for (int i = 0; i < accents.length; i++) {
            int[] c = accents[i];
            ok &= saveItem("tavla.accent." + i, c == null ? "" : String.valueOf((c[0] << 16) | (c[1] << 8) | c[2]));
        }
        ok &= saveItem("tavla.hints", hints ? "1" : "0");
        ok &= saveItem("tavla.animation", animation ? "1" : "0");
        ok &= saveItem("tavla.larger", larger ? "1" : "0");
        return ok;
    }

    /** Window palette, larger text and the menu check marks follow the applied settings. */
    private static void applyAppearance() {
        HTMLElement body = doc.getBody();
        for (int i = 0; i < ThemePalette.count(); i++) {
            toggle(body, "shell-" + i, i == themeIndex);
            el("theme-item-" + i).setAttribute("aria-checked", i == themeIndex ? "true" : "false");
        }
        toggle(body, "larger", larger);
        el("larger-item").setAttribute("aria-checked", larger ? "true" : "false");
        el("hints-item").setAttribute("aria-checked", hints ? "true" : "false");
        el("animation-item").setAttribute("aria-checked", animation ? "true" : "false");
    }

    // ----- controls ---------------------------------------------------------

    private static void bindControls() {
        el("setup-form").addEventListener("submit", e -> {
            e.preventDefault();
            startFromSetup();
        });
        onClick("setup-back", WebMain::showMainMenu);
        onClick("roll", WebMain::rollDice);
        onClick("undo", WebMain::undo);
        onClick("confirm", WebMain::confirm);
        onClick("hint", WebMain::hint);
        onClick("open-settings", () -> openSettings(0));
        onClick("open-menu", () -> leaveGame(WebMain::showMainMenu));
        onClick("rematch", WebMain::restart);
        onClick("result-menu", () -> {
            show("result", false);
            showMainMenu();
        });
        onClick("result-close", WebMain::closeResult);
        for (int i = 0; i < 3; i++) {
            final int index = i;
            onClick("ask-" + i, () -> answer(index));
        }

        // main menu
        onClick("mm-new", WebMain::showSetup);
        onClick("mm-continue", WebMain::continueGame);
        onClick("mm-learn", () -> showInfoPage("learn"));
        onClick("mm-settings", () -> showSettings(0));
        onClick("mm-about", () -> showInfoPage("about"));

        // menu bar
        for (int i = 0; i < MENUS.length; i++) {
            final String name = MENUS[i];
            onClick("menu-" + name, () -> {
                if (name.equals(openMenu)) closeMenus();
                else openMenuList(name, false);
            });
            el("menu-" + name).addEventListener("mouseenter", e -> {
                if (openMenu != null && !name.equals(openMenu)) openMenuList(name, false);
            });
        }
        menuAction("new-game", () -> leaveGame(WebMain::showSetup));
        menuAction("restart", WebMain::requestRestart);
        menuAction("main-menu-item", () -> leaveGame(WebMain::showMainMenu));
        menuAction("appearance-settings", () -> openSettings(0));
        menuAction("rgb-item", () -> openSettings(1));
        menuAction("previews-item", () -> openSettings(0));
        menuAction("gameplay-settings", () -> openSettings(2));
        menuAction("learn-item", () -> leaveGame(() -> showInfoPage("learn")));
        menuAction("about-item", () -> leaveGame(() -> showInfoPage("about")));
        for (int i = 0; i < ThemePalette.count(); i++) {
            final int index = i;
            menuAction("theme-item-" + i, () -> {
                themeIndex = index;
                applyNow();
            });
        }
        menuAction("larger-item", () -> {
            larger = !larger;
            applyNow();
        });
        menuAction("hints-item", () -> {
            hints = !hints;
            applyNow();
        });
        menuAction("animation-item", () -> {
            animation = !animation;
            applyNow();
        });
        doc.addEventListener("pointerdown", (Event e) -> {
            if (openMenu != null && !inside(e.getTarget(), ".menu")) closeMenus();
        });

        // settings page
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            onClick("tab-" + i, () -> showTab(index, false));
        }
        for (int i = 0; i < ThemePalette.count(); i++) {
            final int index = i;
            onClick("theme-card-" + i, () -> {
                dTheme = index;
                draftChanged(null);
            });
        }
        String[] channels = {"rgb-r", "rgb-g", "rgb-b"};
        for (int i = 0; i < channels.length; i++) {
            el(channels[i]).addEventListener("input", e -> {
                dAccents[dTheme] = new int[]{
                    parse(input("rgb-r").getValue(), 0), parse(input("rgb-g").getValue(), 0),
                    parse(input("rgb-b").getValue(), 0)};
                draftChanged(null);
            });
        }
        onClick("rgb-reset", () -> {
            dAccents[dTheme] = null;
            draftChanged(null);
        });
        el("hints").addEventListener("change", e -> {
            dHints = input("hints").isChecked();
            draftChanged(null);
        });
        el("animation").addEventListener("change", e -> {
            dAnimation = input("animation").isChecked();
            draftChanged(null);
        });
        el("larger").addEventListener("change", e -> {
            dLarger = input("larger").isChecked();
            draftChanged(null);
        });
        onClick("settings-defaults", () -> {
            setDraftToDefaults();
            draftChanged("Defaults restored in the preview. Press Apply to use them.");
        });
        onClick("settings-cancel", WebMain::leavePage);
        onClick("settings-apply", WebMain::applyDraft);
        onClick("settings-back", WebMain::requestSettingsBack);
        onClick("learn-back", WebMain::leavePage);
        onClick("about-back", WebMain::leavePage);

        el("mode-ai").addEventListener("change", e -> syncSetup());
        el("mode-local").addEventListener("change", e -> syncSetup());
        el("human-white").addEventListener("change", e -> syncSetup());
        el("human-black").addEventListener("change", e -> syncSetup());

        canvas.addEventListener("pointerdown", (Event e) -> {
            MouseEvent m = (MouseEvent) e;
            e.preventDefault();
            TextRectangle r = canvas.getBoundingClientRect();
            double sx = cssWidth / (double) Math.max(1, r.getWidth());
            double sy = cssHeight / (double) Math.max(1, r.getHeight());
            int x = (int) ((m.getClientX() - r.getLeft()) * sx);
            int y = (int) ((m.getClientY() - r.getTop()) * sy);
            boardClick(new BoardGeometry(cssWidth, cssHeight).hitTest(x, y));
        });
        doc.addEventListener("keydown", (Event e) -> keyDown((KeyboardEvent) e));
    }

    private static void menuAction(String id, Runnable action) {
        onClick(id, () -> {
            closeMenus();
            action.run();
        });
    }

    /** A menu-bar toggle or theme: applied and saved at once, as on the desktop. */
    private static void applyNow() {
        saveSettings();
        applyAppearance();
        resize();
    }

    private static void keyDown(KeyboardEvent k) {
        String key = k.getKey();
        if ("Escape".equals(key)) {
            if (openMenu != null) {
                String name = openMenu;
                closeMenus();
                el("menu-" + name).focus();
            } else if (visible("ask")) {
                answer(askCancel);
            } else if (visible("result")) {
                closeResult();
            } else if (visible("setup")) {
                showMainMenu();
            } else if (visible("menu-overlay")) {
                if (hasGameInProgress()) continueGame();
            } else if ("settings".equals(screen)) {
                requestSettingsBack();
            } else if (!GAME.equals(screen)) {
                leavePage();
            }
            k.preventDefault();
            return;
        }
        if (openMenu != null) {
            menuKey(k, key);
            return;
        }
        HTMLElement active = activeElement();
        String activeId = active == null ? "" : idOf(active);
        if ("settings".equals(screen) && activeId.startsWith("tab-")
                && ("ArrowLeft".equals(key) || "ArrowRight".equals(key))) {
            showTab((settingsTab + ("ArrowRight".equals(key) ? 1 : TABS.length - 1)) % TABS.length, true);
            k.preventDefault();
            return;
        }
        if (activeId.startsWith("menu-") && !activeId.endsWith("-list") && "ArrowDown".equals(key)) {
            openMenuList(activeId.substring(5), true);
            k.preventDefault();
            return;
        }
        String tag = active == null ? "" : active.getTagName();
        if (k.isCtrlKey() || k.isAltKey() || k.isMetaKey() || "INPUT".equals(tag) || "SELECT".equals(tag)) return;
        if (!GAME.equals(screen) || overlayOpen()) return;
        if ("r".equals(key)) rollDice();
        else if ("u".equals(key)) undo();
        else if ("c".equals(key)) confirm();
        else if ("h".equals(key)) hint();
    }

    // ----- menu bar -------------------------------------------------------------

    private static void openMenuList(String name, boolean focusFirst) {
        closeMenus();
        openMenu = name;
        el("menu-" + name).setAttribute("aria-expanded", "true");
        show("menu-" + name + "-list", true);
        if (focusFirst) focusMenuItem(0);
    }

    private static void closeMenus() {
        for (int i = 0; i < MENUS.length; i++) {
            el("menu-" + MENUS[i]).setAttribute("aria-expanded", "false");
            show("menu-" + MENUS[i] + "-list", false);
        }
        openMenu = null;
    }

    @JSBody(params = {"list"}, script = "return Array.prototype.filter.call(list.querySelectorAll('button,a'), function (b) { return !b.disabled; }).length;")
    private static native int menuItemCount(HTMLElement list);

    @JSBody(params = {"list", "i"}, script = "var items = Array.prototype.filter.call(list.querySelectorAll('button,a'), function (b) { return !b.disabled; }); if (items[i]) items[i].focus();")
    private static native void focusMenuIndex(HTMLElement list, int index);

    @JSBody(params = {"list"}, script = "var items = Array.prototype.filter.call(list.querySelectorAll('button,a'), function (b) { return !b.disabled; }); return items.indexOf(document.activeElement);")
    private static native int activeMenuIndex(HTMLElement list);

    @JSBody(params = {"e"}, script = "return e && e.id ? e.id : '';")
    private static native String idOf(HTMLElement e);

    private static void focusMenuItem(int index) {
        HTMLElement list = el("menu-" + openMenu + "-list");
        int count = menuItemCount(list);
        if (count == 0) return;
        focusMenuIndex(list, (index % count + count) % count);
    }

    private static void menuKey(KeyboardEvent k, String key) {
        int at = activeMenuIndex(el("menu-" + openMenu + "-list"));
        int m = 0;
        for (int i = 0; i < MENUS.length; i++) {
            if (MENUS[i].equals(openMenu)) m = i;
        }
        if ("ArrowDown".equals(key)) focusMenuItem(at + 1);
        else if ("ArrowUp".equals(key)) focusMenuItem(at < 0 ? -1 : at - 1);
        else if ("Home".equals(key)) focusMenuItem(0);
        else if ("End".equals(key)) focusMenuItem(-1);
        else if ("ArrowRight".equals(key)) openMenuList(MENUS[(m + 1) % MENUS.length], true);
        else if ("ArrowLeft".equals(key)) openMenuList(MENUS[(m + MENUS.length - 1) % MENUS.length], true);
        else if ("Tab".equals(key)) {
            closeMenus();
            return;
        } else return;
        k.preventDefault();
    }

    // ----- screens ------------------------------------------------------------

    private static boolean overlayOpen() {
        return visible("menu-overlay") || visible("setup") || visible("result") || visible("ask");
    }

    private static boolean hasGameInProgress() {
        return gameStarted && !match.isFinished();
    }

    /** No computer step or checker animation is pending. */
    private static boolean isIdle() {
        return !animating && !match.isComputerTurn() && aiTurn == null;
    }

    /**
     * Leaves the game for a page or card. While the computer is moving or a
     * checker is animating, it opens right after that step instead, so no
     * move is lost while the board is hidden.
     */
    private static void leaveGame(Runnable target) {
        if (!GAME.equals(screen) || overlayOpen() || !gameStarted || isIdle()) {
            target.run();
            return;
        }
        pendingNavigation = target;
        status("The computer is finishing its turn; the page opens right after.");
    }

    private static void runPendingNavigation() {
        if (pendingNavigation != null && isIdle() && !match.isFinished()) {
            Runnable target = pendingNavigation;
            pendingNavigation = null;
            Window.setTimeout(() -> leaveGame(target), 1);
        }
    }

    /** Inert background while a card or dialog is open; menu bar only on the game screen. */
    private static void syncLayers() {
        boolean overlay = overlayOpen();
        boolean onGame = GAME.equals(screen);
        show("game-screen", onGame);
        show("menubar", onGame);
        toggle(el("menubar"), "covered", overlay);
        el("menubar").getStyle().setProperty("visibility", overlay ? "hidden" : "visible");
        setInert(el("menubar"), overlay);
        setInert(el("game-screen"), overlay);
        setInert(el("settings-page"), overlay);
        setInert(el("learn-page"), overlay);
        setInert(el("about-page"), overlay);
        boolean modalOnTop = visible("ask") || visible("result");
        setInert(el("menu-overlay"), modalOnTop);
        setInert(el("setup"), modalOnTop);
    }

    private static void hidePages() {
        show("settings-page", false);
        show("learn-page", false);
        show("about-page", false);
    }

    private static void showMainMenu() {
        closeMenus();
        if (!hasGameInProgress()) {
            stopTimers();
        }
        hidePages();
        screen = GAME;
        show("setup", false);
        show("result", false);
        show("menu-overlay", true);
        boolean live = hasGameInProgress();
        button("mm-continue").setDisabled(!live);
        if (live) el("mm-continue").removeAttribute("title");
        else el("mm-continue").setAttribute("title", "No game in progress to continue.");
        syncLayers();
        resize();
        el("mm-new").focus();
    }

    private static void continueGame() {
        show("menu-overlay", false);
        syncLayers();
        resize();
        button("roll").focus();
    }

    private static void showSetup() {
        closeMenus();
        if (!hasGameInProgress()) stopTimers();
        hidePages();
        screen = GAME;
        show("menu-overlay", false);
        show("result", false);
        show("setup", true);
        syncSetup();
        syncLayers();
        resize();
        input("white-name").focus();
    }

    private static void openSettings(int tab) {
        leaveGame(() -> showSettings(tab));
    }

    private static void showInfoPage(String name) {
        pageFromGame = GAME.equals(screen) && !visible("menu-overlay") && gameStarted;
        returnFocus = activeElement();
        openPage(name);
        String back = pageFromGame ? "Back to game" : "Back to menu";
        el(name + "-back").setInnerText(back);
        if ("learn".equals(name)) drawSampleBoards();
        el(name + "-back").focus();
    }

    private static void openPage(String name) {
        closeMenus();
        show("menu-overlay", false);
        show("setup", false);
        hidePages();
        screen = name;
        show(name + "-page", true);
        syncLayers();
    }

    /** Back from Settings, Learn or About: to the same game, or to the main menu. */
    private static void leavePage() {
        hidePages();
        screen = GAME;
        if (pageFromGame) {
            syncLayers();
            resize();
            HTMLElement target = returnFocus != null && isConnected(returnFocus) ? returnFocus : button("roll");
            target.focus();
        } else {
            showMainMenu();
        }
    }

    @JSBody(params = {"e"}, script = "return !!(e && e.isConnected && e.offsetParent !== null);")
    private static native boolean isConnected(HTMLElement e);

    private static void syncSetup() {
        boolean ai = input("mode-ai").isChecked();
        boolean humanBlack = input("human-black").isChecked();
        ((HTMLSelectElement) el("difficulty")).setDisabled(!ai);
        input("human-white").setDisabled(!ai);
        input("human-black").setDisabled(!ai);
        // Against the computer its side is always called "Computer".
        input("white-name").setDisabled(ai && humanBlack);
        input("black-name").setDisabled(ai && !humanBlack);
        input("white-name").setAttribute("placeholder", ai && humanBlack ? "Computer" : "White");
        input("black-name").setAttribute("placeholder", ai && !humanBlack ? "Computer" : "Black");
    }

    private static void startFromSetup() {
        boolean computer = input("mode-ai").isChecked();
        int difficulty = ((HTMLSelectElement) el("difficulty")).getSelectedIndex();
        int human = input("human-black").isChecked() ? GameState.BLACK : GameState.WHITE;
        String white = computer && human == GameState.BLACK ? "" : input("white-name").getValue();
        String black = computer && human == GameState.WHITE ? "" : input("black-name").getValue();
        startMatch(white, black, computer, difficulty, input("demo").isChecked(), human);
    }

    private static void startMatch(String white, String black, boolean computer, int difficulty,
                                   boolean demo, int humanSide) {
        stopTimers();
        pendingNavigation = null;
        match.setDiceSource(new RandomDice());
        match.newGame(white, black, computer, difficulty, demo, humanSide);
        gameStarted = true;
        selected = -2;
        hintMove = null;
        resultShownFor = null;
        show("setup", false);
        show("result", false);
        show("menu-overlay", false);
        screen = GAME;
        syncLayers();
        refresh();
        resize();
        button("roll").focus();
        if (match.isComputerTurn() && match.isRolled()) {
            // Classroom demo with the computer as White: it plays the fixed 3-1 itself.
            schedule(700, WebMain::afterRoll);
        }
    }

    private static void requestRestart() {
        if (!gameStarted) return;
        if (match.isFinished()) {
            restart();
            return;
        }
        ask("Restart this game?", "The same players start again from the opening position. The current game will be lost.",
            new String[]{"Restart", "Cancel"}, new Runnable[]{WebMain::restart, null}, 1);
    }

    private static void restart() {
        stopTimers();
        // a page that was waiting for the old game's computer move is not opened
        pendingNavigation = null;
        match.setDiceSource(new RandomDice());
        match.rematch();
        selected = -2;
        hintMove = null;
        resultShownFor = null;
        show("result", false);
        show("setup", false);
        show("menu-overlay", false);
        syncLayers();
        refresh();
        button("roll").focus();
    }

    // ----- question dialog (restart, unsaved settings) ---------------------------

    private static void ask(String title, String text, String[] labels, Runnable[] actions, int cancelIndex) {
        returnFocus = activeElement();
        el("ask-title").setInnerText(title);
        el("ask-text").setInnerText(text);
        for (int i = 0; i < 3; i++) {
            show("ask-" + i, i < labels.length);
            if (i < labels.length) el("ask-" + i).setInnerText(labels[i]);
        }
        askActions = actions;
        askCancel = cancelIndex;
        show("ask", true);
        syncLayers();
        el("ask-0").focus();
    }

    private static void answer(int index) {
        if (!visible("ask")) return;
        Runnable action = askActions != null && index < askActions.length ? askActions[index] : null;
        show("ask", false);
        syncLayers();
        if (returnFocus != null && isConnected(returnFocus)) returnFocus.focus();
        if (action != null) action.run();
    }

    // ----- actions ----------------------------------------------------------

    private static boolean humanMoving() {
        return gameStarted && !animating && match.isRolled() && !match.isFinished() && !match.isComputerTurn();
    }

    private static void rollDice() {
        if (!gameStarted || animating || !match.canHumanRoll()) return;
        match.roll();
        afterRoll();
    }

    private static void afterRoll() {
        selected = -2;
        hintMove = null;
        GameState g = match.getGame();
        if (!match.isComputerTurn() && g.bar[g.side] > 0 && match.legalMoves().length > 0) selected = -1;
        refresh();
        if (match.isComputerTurn()) playComputerTurn();
    }

    private static void undo() {
        if (!gameStarted || animating || !match.undo()) return;
        GameState g = match.getGame();
        selected = g.bar[g.side] > 0 ? -1 : -2;
        hintMove = null;
        refresh();
    }

    private static void confirm() {
        if (!gameStarted || animating || match.isComputerTurn() || !match.confirm()) return;
        selected = -2;
        hintMove = null;
        refresh();
        if (match.isComputerTurn()) {
            schedule(700, () -> {
                match.roll();
                afterRoll();
            });
        }
    }

    private static void hint() {
        if (!humanMoving()) return;
        Move h = match.hint();
        if (h == null) {
            status("No legal move: press Confirm Turn to pass.");
            return;
        }
        hintMove = h;
        selected = h.origin;
        status("Hint: " + match.getRules().moveText(h) + " (the Strategic opponent's choice). Tap the ringed point.");
        draw();
    }

    private static void boardClick(int hit) {
        if (!humanMoving()) return;
        GameState g = match.getGame();
        if (hit == BoardGeometry.BAR) {
            if (g.bar[g.side] > 0) {
                selected = -1;
                status("Bar selected. Choose a highlighted entry point.");
                draw();
            }
            return;
        }
        if (hit == BoardGeometry.WHITE_TRAY || hit == BoardGeometry.BLACK_TRAY) {
            int own = g.side == GameState.WHITE ? BoardGeometry.WHITE_TRAY : BoardGeometry.BLACK_TRAY;
            Move m = selected >= 0 && hit == own ? match.findMove(selected, -1) : null;
            if (m != null) animateAndPlay(m);
            else status(selected < 0 ? "Select a checker first, then its tray to bear off."
                : "That checker cannot bear off with these dice.");
            return;
        }
        if (hit < 1 || hit > 24) return;
        int index = hit - 1;
        if (selected != -2) {
            Move m = match.findMove(selected, index);
            if (m != null) {
                animateAndPlay(m);
                return;
            }
        }
        int sign = g.side == GameState.WHITE ? 1 : -1;
        if (g.bar[g.side] > 0) {
            status("A checker on the bar must enter first.");
            return;
        }
        if (g.board[index] * sign > 0) {
            if (index == selected) {
                selected = -2;
                status("Selection cleared.");
            } else if (match.legalMovesFrom(index).length > 0) {
                selected = index;
                status("Point " + hit + " selected. Choose a highlighted destination.");
            } else {
                status("The checker on point " + hit + " has no legal move with these dice.");
            }
            draw();
        } else {
            status(selected == -2 ? "Point " + hit + " has none of your checkers."
                : "That move is blocked or does not match a die.");
        }
    }

    private static void animateAndPlay(Move move) {
        if (animating) return;
        if (!animation) {
            playNow(move);
            return;
        }
        animating = true;
        animMove = move;
        animSide = match.getGame().side;
        animProgress = 0;
        refreshButtons();
        draw();
        int myGeneration = generation;
        double start = now();
        double duration = Math.max(1, 260.0 * delayScale / 100);
        animateStep(myGeneration, start, duration, move);
    }

    private static void animateStep(int myGeneration, double start, double duration, Move move) {
        Window.setTimeout(() -> {
            if (myGeneration != generation) return;
            double t = (now() - start) / duration;
            if (t < 1) {
                animProgress = t * (2 - t);
                draw();
                animateStep(myGeneration, start, duration, move);
                return;
            }
            animating = false;
            animMove = null;
            playNow(move);
        }, 16);
    }

    @JSBody(script = "return Date.now();")
    private static native double now();

    private static void playNow(Move move) {
        boolean computerMove = match.isComputerTurn();
        if (!match.play(move)) {
            status("That move is no longer legal.");
            refresh();
            return;
        }
        GameState g = match.getGame();
        hintMove = null;
        selected = !computerMove && g.bar[g.side] > 0 && match.legalMoves().length > 0 ? -1 : -2;
        if (match.isFinished()) {
            // the result comes first; a page asked for during the last move is dropped
            pendingNavigation = null;
            aiTurn = null;
        }
        refresh();
        if (match.isFinished()) {
            stopTimers();
            showResult();
        } else if (computerMove) {
            nextComputerStep();
        }
    }

    // ----- computer ------------------------------------------------------------

    private static void playComputerTurn() {
        status("Computer rolled " + match.diceText() + " and is thinking...");
        // Let the browser paint the roll before the (synchronous) search.
        schedule(30, () -> {
            aiTurn = match.planComputerTurn();
            aiIndex = 0;
            if (aiTurn == null) {
                status("Computer rolled " + match.diceText() + " and cannot move.");
                schedule(1200, WebMain::finishComputerTurn);
                return;
            }
            status("Computer rolled " + match.diceText() + " and is moving...");
            nextComputerStep();
        });
    }

    private static void nextComputerStep() {
        if (aiTurn != null && aiIndex < aiTurn.count) {
            Move m = aiTurn.moves[aiIndex++];
            schedule(650, () -> animateAndPlay(m));
        } else {
            schedule(700, WebMain::finishComputerTurn);
        }
    }

    private static void finishComputerTurn() {
        aiTurn = null;
        if (match.isComputerTurn() && match.canConfirm()) {
            match.confirm();
            refresh();
            if (pendingNavigation == null) {
                status("Computer finished its turn. " + match.getName(match.getGame().side) + " to roll.");
            }
        }
    }

    private static void schedule(int delay, Runnable action) {
        int myGeneration = generation;
        Window.setTimeout(() -> {
            if (myGeneration == generation) action.run();
        }, Math.max(1, delay * delayScale / 100));
    }

    private static void stopTimers() {
        generation++;
        animating = false;
        animMove = null;
        aiTurn = null;
    }

    // ----- display ----------------------------------------------------------------

    private static void status(String text) {
        el("status").setInnerText(text == null ? "" : text);
    }

    private static void refresh() {
        GameState g = match.getGame();
        updatePlayerCards(g);
        if (!gameStarted) {
            el("turn").setInnerText("NEW GAME");
        } else if (match.isFinished()) {
            el("turn").setInnerText("GAME OVER");
        } else if (g.openingRoll) {
            el("turn").setInnerText("OPENING ROLL");
        } else {
            el("turn").setInnerText((g.side == GameState.WHITE ? "WHITE" : "BLACK") + " TO MOVE");
        }
        el("instruction").setInnerText(instruction(g));
        showDice(g);
        el("dice").setInnerText(g.diceCount == 0 ? "No roll yet" : "Dice: " + match.diceText());
        if (!animating) status(gameStarted ? match.getMessage() : "Choose New Game to start.");
        refreshButtons();
        StringBuilder html = new StringBuilder();
        List<String> history = match.getHistory();
        for (int i = 0; i < history.size(); i++) {
            html.append("<li>").append(escape(history.get(i))).append("</li>");
        }
        el("history").setInnerHTML(html.toString());
        el("history").setAttribute("data-count", String.valueOf(history.size()));
        el("history-box").setScrollTop(1000000);
        draw();
        runPendingNavigation();
    }

    /** Same wording as the desktop player cards. */
    private static void updatePlayerCards(GameState g) {
        for (int side = 0; side < 2; side++) {
            String id = side == GameState.WHITE ? "white" : "black";
            String sideName = side == GameState.WHITE ? "White" : "Black";
            String name = match.getName(side);
            boolean computer = match.isComputerMode() && match.getComputerSide() == side;
            String detail;
            if (computer) {
                String level = TavlaMatch.DIFFICULTY_NAMES[match.getDifficulty()];
                int space = level.indexOf(' ');
                detail = sideName + " · " + (space > 0 ? level.substring(0, space) : level) + " AI";
            } else if (match.isComputerMode()) {
                detail = name.equalsIgnoreCase(sideName) ? "You" : sideName + " · You";
            } else {
                detail = name.equalsIgnoreCase(sideName) ? "Local player" : sideName;
            }
            String state;
            boolean active;
            if (!gameStarted) {
                active = false;
                state = "Waiting";
                detail = sideName;
            } else if (match.isFinished()) {
                active = match.winner() == side;
                state = active ? "Winner" : "Game over";
            } else if (g.openingRoll) {
                active = false;
                state = "Opening roll";
            } else if (g.side == side) {
                active = true;
                state = computer ? "Thinking..." : match.isComputerMode() ? "Your turn" : "To move";
            } else {
                active = false;
                state = "Waiting";
            }
            el(id + "-card-name").setInnerText(name);
            el(id + "-card-detail").setInnerText(detail);
            el(id + "-card-status").setInnerText(state);
            el(id + "-pips").setInnerText(String.valueOf(g.calculatePips(side)));
            el(id + "-bar").setInnerText(String.valueOf(g.bar[side]));
            el(id + "-off").setInnerText(g.borneOff[side] + " / 15");
            toggle(el(id + "-card"), "active", active);
        }
    }

    private static String instruction(GameState g) {
        if (!gameStarted) {
            return "Choose New Game from the menu to start.";
        }
        if (match.isFinished()) {
            return "Game over. Game > Restart plays again; Game > New Game changes the players.";
        }
        if (g.openingRoll) {
            return "Opening roll: each side rolls one die. The higher die starts and plays both numbers.";
        }
        String name = match.getName(g.side);
        return g.side == GameState.WHITE
            ? name + " moves from point 24 toward point 1. Home board: points 1-6."
            : name + " moves from point 1 toward point 24. Home board: points 19-24.";
    }

    private static final double[][][] PIPS = {
        {},
        {{50, 50}},
        {{27, 27}, {73, 73}},
        {{27, 27}, {50, 50}, {73, 73}},
        {{27, 27}, {73, 27}, {27, 73}, {73, 73}},
        {{27, 27}, {73, 27}, {50, 50}, {27, 73}, {73, 73}},
        {{27, 25}, {73, 25}, {27, 50}, {73, 50}, {27, 75}, {73, 75}},
    };

    /** The rail dice: one die per value, four for a double; used dice are dimmed. */
    private static void showDice(GameState g) {
        StringBuilder html = new StringBuilder();
        for (int i = 0; i < g.diceCount; i++) {
            int v = Math.max(0, Math.min(6, g.dice[i]));
            html.append("<span class=\"die").append(g.dieUsed[i] ? " used" : "").append("\">");
            for (int p = 0; p < PIPS[v].length; p++) {
                html.append("<i style=\"left:").append((int) PIPS[v][p][0]).append("%;top:")
                    .append((int) PIPS[v][p][1]).append("%\"></i>");
            }
            html.append("</span>");
        }
        el("dice-view").setInnerHTML(html.toString());
        el("dice-view").setAttribute("data-count", String.valueOf(g.diceCount));
    }

    private static void refreshButtons() {
        boolean canRoll = gameStarted && !animating && match.canHumanRoll();
        boolean canConfirm = gameStarted && !animating && !match.isComputerTurn() && match.canConfirm();
        button("roll").setDisabled(!canRoll);
        button("roll").setInnerHTML(match.getGame().openingRoll ? "<span>Opening <u>R</u>oll</span>" : "<span><u>R</u>oll</span>");
        button("undo").setDisabled(!gameStarted || animating || !match.canUndo());
        button("confirm").setDisabled(!canConfirm);
        button("hint").setDisabled(!humanMoving() || match.legalMoves().length == 0);
        // the next useful action is filled with gold
        toggle(el("roll"), "primary", canRoll);
        toggle(el("confirm"), "primary", canConfirm);
    }

    private static String escape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '<') b.append("&lt;");
            else if (c == '>') b.append("&gt;");
            else if (c == '&') b.append("&amp;");
            else if (c == '"') b.append("&quot;");
            else b.append(c);
        }
        return b.toString();
    }

    private static void showResult() {
        int w = match.winner();
        String text = match.getName(w) + " wins - " + match.resultName();
        if (text.equals(resultShownFor)) return;
        resultShownFor = text;
        el("result-text").setInnerText(text + ".");
        el("result-detail").setInnerText("Pip counts: " + match.getName(0) + " " + match.pips(0) + ", "
            + match.getName(1) + " " + match.pips(1) + ".");
        status(match.getName(w) + " wins - " + match.resultName() + ". Game > Restart plays again.");
        show("result", true);
        syncLayers();
        button("rematch").focus();
    }

    private static void closeResult() {
        show("result", false);
        syncLayers();
        button("open-menu").focus();
    }

    // ----- settings page ---------------------------------------------------------

    private static void showSettings(int tab) {
        pageFromGame = GAME.equals(screen) && !visible("menu-overlay") && gameStarted;
        returnFocus = activeElement();
        dTheme = themeIndex;
        for (int i = 0; i < accents.length; i++) dAccents[i] = accents[i];
        dHints = hints;
        dAnimation = animation;
        dLarger = larger;
        openPage("settings");
        el("settings-back").setInnerText(pageFromGame ? "Back to game" : "Back to menu");
        showTab(tab, false);
        draftChanged(null);
        el("tab-" + tab).focus();
    }

    private static void showTab(int index, boolean focus) {
        settingsTab = index;
        for (int i = 0; i < TABS.length; i++) {
            el("tab-" + i).setAttribute("aria-selected", i == index ? "true" : "false");
            el("tab-" + i).setAttribute("tabindex", i == index ? "0" : "-1");
            show("panel-" + i, i == index);
        }
        if (focus) el("tab-" + index).focus();
        drawSampleBoards();
    }

    private static boolean draftDirty() {
        if (dTheme != themeIndex || dHints != hints || dAnimation != animation || dLarger != larger) return true;
        for (int i = 0; i < accents.length; i++) {
            int[] a = effectiveAccent(dAccents, i);
            int[] b = effectiveAccent(accents, i);
            if (a[0] != b[0] || a[1] != b[1] || a[2] != b[2]) return true;
        }
        return false;
    }

    private static void setDraftToDefaults() {
        dTheme = 0;
        for (int i = 0; i < dAccents.length; i++) dAccents[i] = null;
        dHints = true;
        dAnimation = true;
        dLarger = false;
    }

    /** Shows the draft in every control and preview of every tab. */
    private static void draftChanged(String message) {
        String name = ThemePalette.NAMES[dTheme];
        for (int i = 0; i < ThemePalette.count(); i++) {
            el("theme-card-" + i).setAttribute("aria-pressed", i == dTheme ? "true" : "false");
            StringBuilder tags = new StringBuilder();
            if (i == dTheme) tags.append("<span class=\"tag preview\">Preview</span>");
            if (i == themeIndex) tags.append("<span class=\"tag applied\">Applied</span>");
            if (i == 0) tags.append("<span class=\"tag\">Default</span>");
            el("theme-tags-" + i).setInnerHTML(tags.toString());
        }
        el("preview-title").setInnerText("Preview: " + name);
        el("highlight-title").setInnerText("Highlight colour for " + name);
        HTMLElement sampleCard = el("preview-sample");
        for (int i = 0; i < ThemePalette.count(); i++) toggle(sampleCard, "shell-" + i, i == dTheme);
        toggle(sampleCard, "larger", dLarger);
        toggle(el("larger-sample"), "larger", dLarger);
        toggle(el("larger-sample"), "not-larger", !dLarger);
        int[] c = effectiveAccent(dAccents, dTheme);
        input("rgb-r").setValue(String.valueOf(c[0]));
        input("rgb-g").setValue(String.valueOf(c[1]));
        input("rgb-b").setValue(String.valueOf(c[2]));
        el("rgb-r-value").setInnerText(String.valueOf(c[0]));
        el("rgb-g-value").setInnerText(String.valueOf(c[1]));
        el("rgb-b-value").setInnerText(String.valueOf(c[2]));
        el("rgb-swatch").getStyle().setProperty("background", rgb(c));
        el("rgb-hex").setInnerText(hex(c));
        el("rgb-kind").setInnerText(dAccents[dTheme] == null ? "Theme colour" : "Custom colour");
        el("rgb-value").setInnerText("RGB " + c[0] + ", " + c[1] + ", " + c[2]
            + (dAccents[dTheme] == null ? " (theme default)" : ""));
        input("hints").setChecked(dHints);
        input("animation").setChecked(dAnimation);
        input("larger").setChecked(dLarger);
        boolean dirty = draftDirty();
        button("settings-apply").setDisabled(!dirty);
        toggle(el("settings-apply"), "primary", dirty);
        if (message != null) settingsMessage(message, false);
        else settingsMessage(dirty ? "Unsaved changes: Apply to use them, Cancel to discard." : "", false);
        drawSampleBoards();
    }

    private static void settingsMessage(String text, boolean ok) {
        el("settings-message").setInnerText(text);
        toggle(el("settings-message"), "ok", ok);
    }

    /** Applies and saves the draft; returns null when saved, else an error text. */
    private static String commitDraft() {
        themeIndex = dTheme;
        for (int i = 0; i < accents.length; i++) accents[i] = dAccents[i];
        hints = dHints;
        animation = dAnimation;
        larger = dLarger;
        applyAppearance();
        return saveSettings() ? null : "this browser does not allow saving (private mode or storage blocked).";
    }

    private static void applyDraft() {
        String error = commitDraft();
        draftChanged(null);
        if (error == null) settingsMessage("Settings applied and saved.", true);
        else settingsMessage("Applied for this session, but not saved: " + error, false);
    }

    /** Back / Escape: asks first when there are unsaved changes. */
    private static void requestSettingsBack() {
        if (!draftDirty()) {
            leavePage();
            return;
        }
        ask("Apply your changes?", "You changed settings on this page. Apply them, discard them, or stay here.",
            new String[]{"Apply", "Discard", "Stay"},
            new Runnable[]{() -> {
                String error = commitDraft();
                if (error != null) {
                    draftChanged(null);
                    settingsMessage("Applied for this session, but not saved: " + error, false);
                    return;
                }
                leavePage();
            }, WebMain::leavePage, () -> el("settings-back").focus()}, 2);
    }

    // ----- canvas -------------------------------------------------------------------

    private static void resize() {
        if (canvas == null) return;
        if (!GAME.equals(screen)) {
            drawSampleBoards();
            return;
        }
        HTMLElement wrap = el("board-wrap");
        // a short landscape screen keeps the board beside the controls (see play.css)
        boolean stacked = media("(max-width: 899px), (max-height: 499px)")
            && !media("(max-height: 499px) and (min-aspect-ratio: 4/3)");
        int availW = Math.max(240, wrap.getClientWidth());
        int availH = stacked ? Math.max(200, Window.current().getInnerHeight() - 24)
            : Math.max(200, wrap.getClientHeight());
        double w = availW;
        // beside the rails the board may be a little taller, as on the desktop
        double h = Math.min(w / (stacked ? 1.42 : 1.3), availH);
        if (h < w / 2.2) w = h * 2.2;
        cssWidth = (int) w;
        cssHeight = (int) h;
        double dpr = Window.current().getDevicePixelRatio();
        if (dpr < 1) dpr = 1;
        canvas.setWidth((int) (cssWidth * dpr));
        canvas.setHeight((int) (cssHeight * dpr));
        canvas.getStyle().setProperty("width", cssWidth + "px");
        canvas.getStyle().setProperty("height", cssHeight + "px");
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        draw();
    }

    private static void draw() {
        if (ctx == null || cssWidth == 0) return;
        GameState g = match.getGame();
        Board b = new Board(ctx, cssWidth, cssHeight, g, themeIndex, accents[themeIndex]);
        b.showHints = hints;
        b.human = humanMoving();
        b.selected = selected;
        if (b.human) {
            b.legal = match.legalMoves();
            b.fromSelected = selected != -2 ? match.legalMovesFrom(selected) : new Move[0];
        }
        b.hint = hintMove;
        b.animMove = animMove;
        b.animSide = animSide;
        b.animProgress = animProgress;
        b.paint();
        publishState(b.geo, g);
    }

    /** A board drawn on a page canvas at its CSS width: previews and the Learn diagram. */
    private static Board sampleBoard(String id, double aspect, int theme, int[] accent, int sel) {
        return sampleBoard(id, aspect, theme, accent, sel, true);
    }

    private static Board sampleBoard(String id, double aspect, int theme, int[] accent, int sel, boolean labels) {
        HTMLCanvasElement c = (HTMLCanvasElement) el(id);
        int w = c.getClientWidth();
        if (w <= 0) return null;
        int h = (int) (w / aspect);
        double dpr = Math.max(1, Window.current().getDevicePixelRatio());
        c.setWidth((int) (w * dpr));
        c.setHeight((int) (h * dpr));
        c.getStyle().setProperty("height", h + "px");
        CanvasRenderingContext2D cx = (CanvasRenderingContext2D) c.getContext("2d");
        cx.setTransform(dpr, 0, 0, dpr, 0, 0);
        Board b = new Board(cx, w, h, sample.getGame(), theme, accent);
        b.labels = labels;
        b.showHints = true;
        b.human = sel != -3;
        b.selected = sel == -3 ? -2 : sel;
        b.legal = sample.legalMoves();
        b.fromSelected = sel >= 0 ? sample.legalMovesFrom(sel) : new Move[0];
        b.paint();
        return b;
    }

    private static void drawSampleBoards() {
        if ("settings".equals(screen)) {
            if (settingsTab == 0) {
                for (int i = 0; i < ThemePalette.count(); i++) {
                    sampleBoard("theme-thumb-" + i, 1.6, i, dAccents[i], -2, false);
                }
                sampleBoard("preview-board", 1.42, dTheme, dAccents[dTheme], 7);
            } else if (settingsTab == 1) {
                sampleBoard("highlight-board", 1.42, dTheme, dAccents[dTheme], 7);
            }
        } else if ("learn".equals(screen)) {
            Board b = sampleBoard("learn-board", 1.42, themeIndex, accents[themeIndex], -3);
            if (b != null) {
                b.arrow(8, 5, "3");
                b.arrow(6, 5, "1");
            }
        }
    }

    /**
     * Writes a compact description of the position on the canvas element
     * (data-state, data-places). Used by the accessibility label and by the
     * automated browser test to find where to tap; it never drives the game.
     */
    private static void publishState(BoardGeometry b, GameState g) {
        StringBuilder s = new StringBuilder();
        s.append("side=").append(g.side).append(";phase=").append(g.phase).append(";anim=").append(animating)
            .append(";finished=").append(match.isFinished()).append(";human=").append(humanMoving())
            .append(";selected=").append(selected).append(";pips=").append(g.calculatePips(0)).append(',')
            .append(g.calculatePips(1)).append(";off=").append(g.borneOff[0]).append(',').append(g.borneOff[1])
            .append(";bar=").append(g.bar[0]).append(',').append(g.bar[1]).append(";board=");
        for (int i = 0; i < 24; i++) s.append(g.board[i]).append(i < 23 ? "," : "");
        s.append(";legal=");
        Move[] moves = humanMoving() ? match.legalMoves() : new Move[0];
        for (int i = 0; i < moves.length; i++) {
            s.append(moves[i].origin).append('>').append(moves[i].destination).append(i + 1 < moves.length ? "," : "");
        }
        s.append(";winner=").append(match.winner()).append(";points=").append(match.winPoints());
        canvas.setAttribute("data-state", s.toString());
        StringBuilder p = new StringBuilder();
        for (int point = 1; point <= 24; point++) {
            p.append(point).append(':').append(b.pointCenterX(point)).append(',').append(b.checkerY(point, 0, 1)).append(';');
        }
        p.append("bar:").append(b.barX()).append(',').append(b.middle - b.radius - 10).append(';');
        p.append("wt:").append(b.trayX() + b.trayInnerWidth() / 2).append(',').append(b.trayCenterY(0)).append(';');
        p.append("bt:").append(b.trayX() + b.trayInnerWidth() / 2).append(',').append(b.trayCenterY(1));
        canvas.setAttribute("data-places", p.toString());
        canvas.setAttribute("aria-label", "Tavla board. " + el("turn").getInnerText() + ". "
            + match.diceText() + ". White pips " + g.calculatePips(0) + ", Black pips " + g.calculatePips(1) + ".");
    }

    /**
     * Draws one board on one canvas. The drawing and its geometry are the
     * same as before; they only read the position, theme and selection from
     * this object so that the Settings previews and the Learn diagram can use
     * the same code as the game board.
     */
    private static final class Board {
        final CanvasRenderingContext2D ctx;
        final BoardGeometry geo;
        final GameState g;
        final int theme;
        final int[] accentOverride;
        boolean showHints;
        boolean human;
        boolean labels = true;
        int selected = -2;
        Move[] legal = new Move[0];
        Move[] fromSelected = new Move[0];
        Move hint;
        Move animMove;
        int animSide;
        double animProgress;

        Board(CanvasRenderingContext2D ctx, int width, int height, GameState g, int theme, int[] accent) {
            this.ctx = ctx;
            this.geo = new BoardGeometry(width, height);
            this.g = g;
            this.theme = theme;
            this.accentOverride = accent;
        }

        int[] color(int role) {
            if (role == ThemePalette.ACCENT && accentOverride != null) {
                return accentOverride;
            }
            return ThemePalette.rgb(theme, role);
        }

        void paint() {
            BoardGeometry b = geo;
            int[] frame = color(ThemePalette.FRAME);
            int[] field = color(ThemePalette.FIELD);
            int[] accent = color(ThemePalette.ACCENT);
            int[] dark = color(ThemePalette.POINT_DARK);
            int[] light = color(ThemePalette.POINT_LIGHT);
            int[] frameDark = {frame[0] * 7 / 10, frame[1] * 7 / 10, frame[2] * 7 / 10};

            ctx.setFillStyle(rgb(frame));
            ctx.fillRect(0, 0, b.width, b.height);
            ctx.setFillStyle(rgb(field));
            ctx.fillRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);
            ctx.setFillStyle(rgb(frameDark));
            ctx.fillRect(b.barLeft, b.frame, b.barRight - b.barLeft, b.height - 2 * b.frame);
            ctx.setStrokeStyle(rgb(accent));
            ctx.setLineWidth(2);
            ctx.strokeRect(b.fieldLeft, b.frame, b.fieldRight - b.fieldLeft, b.height - 2 * b.frame);

            int fontSize = Math.max(9, Math.min(14, b.pointWidth / 4));
            ctx.setFont("bold " + fontSize + "px sans-serif");
            ctx.setTextAlign("center");
            int[] label = readableOn(field);
            for (int p = 1; p <= 24; p++) {
                triangle(p, rgb(p % 2 == 0 ? light : dark));
                ctx.setStrokeStyle(rgb(dark));
                ctx.setLineWidth(1);
                ctx.stroke();
                if (!labels) continue;
                ctx.setFillStyle(rgb(label));
                boolean top = b.isTopPoint(p);
                ctx.setTextBaseline(top ? "bottom" : "top");
                ctx.fillText(String.valueOf(p), b.pointCenterX(p), top ? b.top - 2 : b.bottom + 2);
            }
            drawTrays(frameDark, accent);
            drawHighlights(accent);
            drawCheckers(accent);
            drawDice(accent);
            if (animMove != null) {
                int[] from = place(animMove.origin, true);
                int[] to = place(animMove.destination, false);
                checker(from[0] + (to[0] - from[0]) * animProgress, from[1] + (to[1] - from[1]) * animProgress,
                    animSide == GameState.WHITE, accent);
            }
        }

        void triangle(int p, String fill) {
            BoardGeometry b = geo;
            int cx = b.pointCenterX(p);
            int half = b.pointWidth / 2;
            boolean top = b.isTopPoint(p);
            int base = top ? b.top : b.bottom;
            int tip = top ? b.top + b.depth : b.bottom - b.depth;
            ctx.beginPath();
            ctx.moveTo(cx - half, base);
            ctx.lineTo(cx + half, base);
            ctx.lineTo(cx, tip);
            ctx.closePath();
            ctx.setFillStyle(fill);
            ctx.fill();
        }

        void circle(double x, double y, double r) {
            ctx.beginPath();
            ctx.arc(x, y, r, 0, Math.PI * 2);
        }

        void checker(double x, double y, boolean white, int[] accent) {
            int[] fill = color(white ? ThemePalette.WHITE_CHECKER : ThemePalette.BLACK_CHECKER);
            int[] edge = white ? color(ThemePalette.BLACK_CHECKER) : accent;
            circle(x, y, geo.radius);
            ctx.setFillStyle(rgb(fill));
            ctx.fill();
            ctx.setLineWidth(2);
            ctx.setStrokeStyle(rgb(edge));
            ctx.stroke();
            circle(x, y, geo.radius * 0.6);
            ctx.setLineWidth(1);
            ctx.setStrokeStyle(white ? "rgba(0,0,0,0.16)" : "rgba(255,255,255,0.28)");
            ctx.stroke();
        }

        void drawTrays(int[] frameDark, int[] accent) {
            BoardGeometry b = geo;
            for (int side = 0; side < 2; side++) {
                int x = b.trayX();
                int y = b.trayY(side);
                int w = b.trayInnerWidth();
                int h = b.trayHeight();
                ctx.setFillStyle(rgb(frameDark));
                ctx.fillRect(x, y, w, h);
                ctx.setStrokeStyle(rgb(accent));
                ctx.setLineWidth(1.5);
                ctx.strokeRect(x, y, w, h);
                int slab = Math.max(3, Math.min(8, (h - 30) / 15));
                int[] c = color(side == GameState.WHITE ? ThemePalette.WHITE_CHECKER : ThemePalette.BLACK_CHECKER);
                for (int i = 0; i < g.borneOff[side]; i++) {
                    int sy = side == GameState.WHITE ? y + h - 4 - (i + 1) * slab : y + 4 + i * slab;
                    ctx.setFillStyle(rgb(c));
                    ctx.fillRect(x + 4, sy, w - 8, slab - 1);
                }
                ctx.setFillStyle(rgb(readableOn(frameDark)));
                ctx.setFont("bold 11px sans-serif");
                ctx.setTextAlign("center");
                ctx.setTextBaseline(side == GameState.WHITE ? "top" : "bottom");
                String label = "OFF " + g.borneOff[side];
                if (ctx.measureText(label).getWidth() > w - 4) label = String.valueOf(g.borneOff[side]);
                ctx.fillText(label, x + w / 2.0, side == GameState.WHITE ? y + 4 : y + h - 4);
            }
        }

        void drawHighlights(int[] accent) {
            BoardGeometry b = geo;
            if (!showHints || !human) return;
            ctx.setStrokeStyle(rgb(accent));
            if (selected == -2) {
                Move[] moves = legal;
                ctx.setLineWidth(3);
                for (int i = 0; i < moves.length; i++) {
                    int o = moves[i].origin;
                    if (o < 0) continue;
                    int drawn = Math.min(Math.abs(g.board[o]), 6);
                    circle(b.pointCenterX(o + 1), b.checkerY(o + 1, drawn - 1, drawn), b.radius + 2);
                    ctx.stroke();
                }
                return;
            }
            double sx;
            double sy;
            if (selected == -1) {
                sx = b.barX();
                sy = b.barCheckerY(g.side, Math.max(0, g.bar[g.side] - 1));
            } else {
                int drawn = Math.max(1, Math.min(Math.abs(g.board[selected]), 6));
                sx = b.pointCenterX(selected + 1);
                sy = b.checkerY(selected + 1, drawn - 1, drawn);
            }
            ctx.setLineWidth(4);
            circle(sx, sy, b.radius + 4);
            ctx.stroke();
            Move[] moves = fromSelected;
            for (int i = 0; i < moves.length; i++) {
                Move m = moves[i];
                if (m.destination == -1) {
                    ctx.setFillStyle(rgba(accent, 0.45));
                    ctx.fillRect(b.trayX(), b.trayY(g.side), b.trayInnerWidth(), b.trayHeight());
                    continue;
                }
                int p = m.destination + 1;
                triangle(p, rgba(accent, 0.45));
                int n = Math.abs(g.board[m.destination]);
                int sign = g.side == GameState.WHITE ? 1 : -1;
                int landing = g.board[m.destination] * sign > 0 ? Math.min(n, 5) : 0;
                int cy = b.checkerY(p, landing, Math.max(1, Math.min(n + 1, 6)));
                circle(b.pointCenterX(p), cy, b.radius / 2.0);
                ctx.setFillStyle(rgb(accent));
                ctx.fill();
                if (hint != null && hint.origin == m.origin && hint.destination == m.destination) {
                    ctx.setLineWidth(3);
                    circle(b.pointCenterX(p), cy, b.radius + 3);
                    ctx.stroke();
                }
            }
        }

        void drawCheckers(int[] accent) {
            BoardGeometry b = geo;
            int font = Math.max(10, b.radius * 3 / 4);
            for (int index = 0; index < 24; index++) {
                int count = g.board[index];
                if (animMove != null && animMove.origin == index) count -= animSide == GameState.WHITE ? 1 : -1;
                if (count == 0) continue;
                boolean white = count > 0;
                int amount = Math.abs(count);
                int drawn = Math.min(amount, 6);
                int p = index + 1;
                for (int i = 0; i < drawn; i++) checker(b.pointCenterX(p), b.checkerY(p, i, drawn), white, accent);
                if (amount > drawn) {
                    ctx.setFillStyle(rgb(color(white ? ThemePalette.BLACK_CHECKER : ThemePalette.WHITE_CHECKER)));
                    ctx.setFont("bold " + font + "px sans-serif");
                    ctx.setTextAlign("center");
                    ctx.setTextBaseline("middle");
                    ctx.fillText(String.valueOf(amount), b.pointCenterX(p), b.checkerY(p, drawn - 1, drawn));
                }
            }
            for (int side = 0; side < 2; side++) {
                int count = g.bar[side];
                if (animMove != null && animMove.origin == -1 && animSide == side) count--;
                for (int i = 0; i < count && i < 4; i++) checker(b.barX(), b.barCheckerY(side, i), side == 0, accent);
                if (count > 4) {
                    ctx.setFillStyle(rgb(accent));
                    ctx.fillText("x" + count, b.barX(), b.barCheckerY(side, 4));
                }
            }
        }

        void drawDice(int[] accent) {
            BoardGeometry b = geo;
            int count = g.diceCount;
            if (count == 0) return;
            int size = b.diceSize();
            int[] face = color(g.side == 0 ? ThemePalette.WHITE_CHECKER : ThemePalette.BLACK_CHECKER);
            int[] pip = color(g.side == 0 ? ThemePalette.BLACK_CHECKER : ThemePalette.WHITE_CHECKER);
            for (int i = 0; i < count; i++) {
                int x = b.diceX(i, count);
                int y = b.diceY();
                double alpha = g.dieUsed[i] ? 0.35 : 1.0;
                ctx.setFillStyle(rgba(face, alpha));
                ctx.fillRect(x, y, size, size);
                ctx.setStrokeStyle(rgb(accent));
                ctx.setLineWidth(2);
                ctx.strokeRect(x, y, size, size);
                ctx.setFillStyle(rgba(pip, alpha));
                int v = g.dice[i];
                double d = Math.max(1.5, size / 12.0);
                double a = x + size / 4.0, c = x + size / 2.0, e = x + size * 0.75;
                double t = y + size / 4.0, m = y + size / 2.0, bo = y + size * 0.75;
                if (v % 2 == 1) { circle(c, m, d); ctx.fill(); }
                if (v >= 2) { circle(a, t, d); ctx.fill(); circle(e, bo, d); ctx.fill(); }
                if (v >= 4) { circle(e, t, d); ctx.fill(); circle(a, bo, d); ctx.fill(); }
                if (v == 6) { circle(a, m, d); ctx.fill(); circle(e, m, d); ctx.fill(); }
            }
        }

        int[] place(int index, boolean origin) {
            BoardGeometry b = geo;
            if (index == -1) {
                if (origin) return new int[]{b.barX(), b.barCheckerY(animSide, Math.max(0, g.bar[animSide] - 1))};
                return new int[]{b.trayX() + b.trayInnerWidth() / 2, b.trayCenterY(animSide)};
            }
            int n = Math.abs(g.board[index]);
            int sign = animSide == GameState.WHITE ? 1 : -1;
            boolean own = g.board[index] * sign > 0;
            int slot = origin ? n - 1 : (own ? n : 0);
            int drawn = Math.max(1, Math.min(origin ? n : n + 1, 6));
            return new int[]{b.pointCenterX(index + 1), b.checkerY(index + 1, Math.min(slot, drawn - 1), drawn)};
        }

        /** Learn diagram: a curved arrow from the top checker of one point to another, with the die. */
        void arrow(int fromPoint, int toPoint, String die) {
            BoardGeometry b = geo;
            int[] accent = color(ThemePalette.ACCENT);
            int n = Math.max(1, Math.min(Math.abs(g.board[fromPoint - 1]), 6));
            double x1 = b.pointCenterX(fromPoint);
            double y1 = b.checkerY(fromPoint, n - 1, n);
            double x2 = b.pointCenterX(toPoint);
            double y2 = b.checkerY(toPoint, 0, 1) - b.radius;
            double cx = (x1 + x2) / 2;
            double cy = Math.min(y1, y2) - b.radius * (Math.abs(fromPoint - toPoint) > 1 ? 5.5 : 3.5);
            ctx.setStrokeStyle(rgb(accent));
            ctx.setLineWidth(3);
            ctx.beginPath();
            ctx.moveTo(x1, y1 - b.radius);
            ctx.quadraticCurveTo(cx, cy, x2, y2);
            ctx.stroke();
            double angle = Math.atan2(y2 - cy, x2 - cx);
            double head = Math.max(6, b.radius * 0.6);
            ctx.beginPath();
            ctx.moveTo(x2, y2);
            ctx.lineTo(x2 - head * Math.cos(angle - 0.45), y2 - head * Math.sin(angle - 0.45));
            ctx.lineTo(x2 - head * Math.cos(angle + 0.45), y2 - head * Math.sin(angle + 0.45));
            ctx.closePath();
            ctx.setFillStyle(rgb(accent));
            ctx.fill();
            double lx = (x1 + 2 * cx + x2) / 4;
            double ly = (y1 - b.radius + 2 * cy + y2) / 4;
            double box = Math.max(16, b.radius * 1.2);
            ctx.setFillStyle(rgb(color(ThemePalette.BLACK_CHECKER)));
            ctx.fillRect(lx - box / 2, ly - box / 2, box, box);
            ctx.setFillStyle(rgb(color(ThemePalette.WHITE_CHECKER)));
            ctx.setFont("bold " + (int) (box * 0.7) + "px sans-serif");
            ctx.setTextAlign("center");
            ctx.setTextBaseline("middle");
            ctx.fillText(die, lx, ly + 1);
        }
    }

    // ----- self test --------------------------------------------------------------

    private static void runSelfTest() {
        HTMLElement out = el("selftest");
        String text;
        try {
            text = Fixtures.transcript();
        } catch (Throwable t) {
            text = "SELFTEST ERROR " + t;
        }
        out.setInnerText(text);
        out.removeAttribute("hidden");
        out.setAttribute("data-done", "1");
        log(text);
    }
}

#include "raylib.h"
#include "game.h"
#include "rules.h"
#include "themes.h"
#include "board_layout.h"
#include <stdio.h>
#include <string.h>

#define SCREEN_WIDTH 1280
#define SCREEN_HEIGHT 720
#define BOARD_X 218
#define BOARD_WIDTH 806

typedef enum {
    SCREEN_WELCOME, SCREEN_MENU, SCREEN_GAME, SCREEN_SETTINGS,
    SCREEN_LEARN, SCREEN_ABOUT, SCREEN_RESULTS
} Screen;

static Screen screen = SCREEN_WELCOME;
static ThemeId theme_id = THEME_ROYAL_WALNUT;
static ThemeId applied_theme = THEME_ROYAL_WALNUT;
static ThemeId preview_theme = THEME_ROYAL_WALNUT;
static GameState game;
static GameSnapshot undo_snapshot;
static bool undo_available = false;
static int selected_origin = -2;
static double welcome_start;
static char message[128] = "Roll to begin.";
static char settings_message[128] = "";
static BoardLayout board_layout;
static RenderTexture2D logical_canvas;
static Vector2 mouse_position;
static bool click_available;
static bool debug_overlay;
static bool game_started;

static bool saveThemePreference(ThemeId id)
{
    FILE *file = fopen("settings.dat", "w");
    if (!file) return false;
    int written = fprintf(file, "1 %d\n", (int)id);
    int closed = fclose(file);
    return written >= 0 && closed == 0;
}

static ThemeId loadThemePreference(void)
{
    int version;
    int id;
    FILE *file = fopen("settings.dat", "r");
    if (!file) return THEME_ROYAL_WALNUT;
    int parsed = fscanf(file, "%d %d", &version, &id);
    fclose(file);
    if (parsed != 2 || version != 1 || id < THEME_ROYAL_WALNUT ||
        id > THEME_SCANDINAVIAN)
        return THEME_ROYAL_WALNUT;
    return (ThemeId)id;
}

static void applyMove(const Move *move)
{
    int origin_number = move->origin >= 0 ? move->origin + 1 : 0;
    Player side = game.side;
    gameSnapshot(&game, &undo_snapshot);
    undo_available = true;
    if (!rulesApplyMove(&game, move)) {
        gameRestore(&game, &undo_snapshot);
        undo_available = false;
        snprintf(message, sizeof(message), "Move could not be applied.");
        return;
    }

    int remaining = 0;
    for (int i = 0; i < game.dice_count; ++i)
        if (!game.die_used[i]) ++remaining;

    if (move->destination == -1) {
        snprintf(message, sizeof(message), "%s bore off from %d using %d. Dice left: %d.",
                 side == PLAYER_WHITE ? "White" : "Black",
                 origin_number, move->die, remaining);
    } else {
        snprintf(message, sizeof(message), "%s moved %d to %d using %d. Dice left: %d.",
                 side == PLAYER_WHITE ? "White" : "Black",
                 origin_number, move->destination + 1, move->die, remaining);
    }
    selected_origin = -2;
    if (game.phase == GAME_OVER) {
        screen = SCREEN_RESULTS;
        game_started = false;
        snprintf(message, sizeof(message), "%s wins!",
                 side == PLAYER_WHITE ? "White" : "Black");
    }
}

static bool pointInside(Rectangle r, Vector2 p)
{
    return p.x >= r.x && p.x <= r.x + r.width &&
           p.y >= r.y && p.y <= r.y + r.height;
}

static Vector2 getLogicalMouse(void)
{
    Vector2 point;
    boardLayoutScreenToVirtual(GetScreenWidth(), GetScreenHeight(),
                               mouse_position.x, mouse_position.y,
                               &point.x, &point.y);
    return point;
}

static bool consumeClick(Rectangle bounds)
{
    Vector2 point = getLogicalMouse();
    if (!click_available || !pointInside(bounds, point))
        return false;
    click_available = false;
    return true;
}

static void drawButton(Rectangle r, const char *text, bool enabled)
{
    const Theme *theme = themesGet(theme_id);
    bool hover = pointInside(r, getLogicalMouse()) && enabled;
    Color fill = enabled ? (hover ? theme->accent : theme->panel) : Fade(theme->panel, 0.55f);
    DrawRectangleRounded(r, 0.12f, 8, fill);
    DrawRectangleRoundedLines(r, 0.12f, 8, enabled ? theme->accent : Fade(theme->accent, 0.35f));
    int width = MeasureText(text, 20);
    DrawText(text, (int)(r.x + (r.width - width) / 2), (int)(r.y + 12), 20,
             enabled ? theme->field : Fade(theme->field, 0.45f));
}

static bool button(Rectangle r, const char *text, bool enabled)
{
    (void)text;
    return enabled && consumeClick(r);
}

static void drawPoint(int index, float x, float y, float width, float height, bool top)
{
    const Theme *theme = themesGet(theme_id);
    Color color = ((index / 6) % 2 == (index % 2)) ? theme->point_light : theme->point_dark;
    if (top) {
        DrawTriangle((Vector2){x,y}, (Vector2){x+width,y},
                     (Vector2){x+width/2,y+height}, color);
    } else {
        DrawTriangle((Vector2){x,y}, (Vector2){x+width,y},
                     (Vector2){x+width/2,y-height}, color);
    }
    DrawTriangleLines((Vector2){x,y}, (Vector2){x+width,y},
                      (Vector2){x+width/2,y+(top ? height : -height)},
                      Fade(theme->accent, 0.38f));
}

static void drawChecker(int index, int stack_pos, int x, int y_top, bool top)
{
    const Theme *theme = themesGet(theme_id);
    int count = game.board[index];
    if (count == 0) return;
    Color face = count > 0 ? theme->white_checker : theme->black_checker;
    Color rim = count > 0 ? theme->black_checker : theme->accent;
    int cy = top ? y_top + 22 + stack_pos * 42 : y_top - 22 - stack_pos * 42;
    DrawCircle(x, cy, 18, rim);
    DrawCircle(x, cy, 15, face);
    DrawCircleLines(x, cy, 15, Fade(theme->accent, 0.8f));
}

static void drawDie(int x, int y, int value, bool used)
{
    const Theme *theme = themesGet(theme_id);
    Rectangle box = {(float)x, (float)y, 46, 42};
    DrawRectangleRounded(box, 0.18f, 6,
                         used ? Fade(theme->field, 0.3f) : theme->field);
    DrawRectangleRoundedLines(box, 0.18f, 6, theme->accent);
    const int patterns[7][9] = {
        {0,0,0,0,0,0,0,0,0},
        {0,0,0,0,1,0,0,0,0},
        {1,0,0,0,0,0,0,0,1},
        {1,0,0,0,1,0,0,0,1},
        {1,0,1,0,0,0,1,0,1},
        {1,0,1,0,1,0,1,0,1},
        {1,0,1,1,0,1,1,0,1}
    };
    if (value < 1 || value > 6) return;
    for (int row = 0; row < 3; ++row) {
        for (int col = 0; col < 3; ++col) {
            if (patterns[value][row * 3 + col]) {
                int px = x + 10 + col * 13;
                int py = y + 8 + row * 13;
                DrawCircle(px, py, 3, used ? Fade(theme->frame, 0.45f) : theme->frame);
            }
        }
    }
}

static void drawWrappedMessage(const char *text, int x, int y, int max_width,
                               int font_size, Color color)
{
    char line[192] = "";
    int line_y = y;
    const char *cursor = text;
    while (*cursor) {
        char word[48];
        int length = 0;
        while (*cursor && *cursor != ' ' && length < (int)sizeof(word) - 1)
            word[length++] = *cursor++;
        word[length] = '\0';
        while (*cursor == ' ') ++cursor;

        char candidate[256];
        snprintf(candidate, sizeof(candidate), "%s%s%s", line,
                 line[0] ? " " : "", word);
        if (line[0] && MeasureText(candidate, font_size) > max_width) {
            DrawText(line, x, line_y, font_size, color);
            line_y += font_size + 4;
            snprintf(line, sizeof(line), "%s", word);
        } else {
            size_t length = strlen(candidate);
            if (length >= sizeof(line)) length = sizeof(line) - 1;
            memcpy(line, candidate, length);
            line[length] = '\0';
        }
    }
    if (line[0]) DrawText(line, x, line_y, font_size, color);
}

static void drawBoard(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, BOARD_X, SCREEN_HEIGHT, theme->background);
    DrawRectangle(BOARD_X, 0, BOARD_WIDTH, SCREEN_HEIGHT, theme->frame);
    DrawRectangle(BOARD_X + 12, 12, BOARD_WIDTH - 24, SCREEN_HEIGHT - 24, theme->field);
    DrawRectangle((int)board_layout.bar_left, 12,
                  (int)(board_layout.bar_right - board_layout.bar_left), 696, theme->frame);

    float left_width = (board_layout.bar_left - board_layout.left) / 6.0f;
    float right_width = (board_layout.right - board_layout.bar_right) / 6.0f;
    for (int col = 0; col < 6; ++col) {
        drawPoint(12 + col, board_layout.left + col * left_width,
                  board_layout.top, left_width, 300, true);
        drawPoint(18 + col, board_layout.bar_right + col * right_width,
                  board_layout.top, right_width, 300, true);
        drawPoint(11 - col, board_layout.left + col * left_width,
                  board_layout.bottom, left_width, 300, false);
        drawPoint(5 - col, board_layout.bar_right + col * right_width,
                  board_layout.bottom, right_width, 300, false);
    }

    for (int point = 1; point <= 24; ++point) {
        int index = boardLayoutPointIndex(point);
        bool top = point >= 13;
        int x = (int)boardLayoutPointCenterX(board_layout, point);
        int abs_count = game.board[index] < 0 ? -game.board[index] : game.board[index];
        int visible = abs_count > 5 ? 5 : abs_count;
        for (int stack = 0; stack < visible; ++stack)
            drawChecker(index, stack, x, top ? 12 : 708, top);
        if (abs_count > 5)
            DrawText(TextFormat("%d", abs_count), x - 8, top ? 195 : 505, 16, theme->accent);
        int label_y = top ? 314 : 388;
        DrawText(TextFormat("%d", point), x - 6, label_y, 12, theme->frame);
    }

    DrawRectangle((int)board_layout.bar_left + 12, 330, 78, 60, theme->accent);
    DrawText("BAR", (int)board_layout.bar_left + 19, 334, 13, theme->frame);
    DrawText(TextFormat("W %d / B %d", game.bar[0], game.bar[1]),
             (int)board_layout.bar_left + 15, 355, 12, theme->frame);
    for (int side = PLAYER_WHITE; side <= PLAYER_BLACK; ++side) {
        int visible = game.bar[side] > 4 ? 4 : game.bar[side];
        int y = side == PLAYER_WHITE ? 318 : 398;
        for (int stack = 0; stack < visible; ++stack) {
            int cy = y + (side == PLAYER_WHITE ? -stack * 17 : stack * 17);
            DrawCircle(621, cy, 8, side == PLAYER_WHITE ? theme->white_checker : theme->black_checker);
            DrawCircleLines(621, cy, 8, theme->accent);
        }
    }

    Move moves[96];
    int move_count = game.phase == GAME_MOVE
        ? rulesGenerateMoves(&game, moves, 96) : 0;
    for (int i = 0; i < move_count; ++i) {
        if (moves[i].origin == selected_origin && moves[i].destination >= 0) {
            int point = moves[i].destination + 1;
            float cx = boardLayoutPointCenterX(board_layout, point);
            float cy = point >= 13 ? 265.0f : 455.0f;
            DrawCircleLines((int)cx, (int)cy, 20, theme->accent);
            DrawCircleLines((int)cx, (int)cy, 17, theme->field);
            DrawText(TextFormat("%d", moves[i].die), (int)cx - 4,
                     point >= 13 ? 278 : 432, 12, theme->accent);
        }
    }

    if (selected_origin >= 0) {
        float cx = boardLayoutPointCenterX(board_layout, selected_origin + 1);
        DrawCircleLines((int)cx, selected_origin + 1 >= 13 ? 35 : 685,
                        20, theme->accent);
    }

    if (debug_overlay) {
        Vector2 mouse = getLogicalMouse();
        BoardHit hit = boardLayoutHitTest(board_layout, mouse.x, mouse.y);
        DrawText(TextFormat("Mouse %.0f, %.0f  Point %d",
                            mouse.x, mouse.y, hit.point_number),
                 20, 690, 14, theme->accent);
    }
}

static void drawSidePanels(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(1024, 0, 256, SCREEN_HEIGHT, theme->background);
    DrawText("Tavla Studio", 1045, 24, 24, theme->field);
    DrawText(game.opening_roll ? "OPENING ROLL" :
             (game.side == PLAYER_WHITE ? "WHITE TO MOVE" : "BLACK TO MOVE"),
             1045, 64, 20, theme->accent);

    for (int die = 0; die < game.dice_count; ++die) {
        int x = 1045 + (die % 2) * 58;
        int y = 102 + (die / 2) * 52;
        drawDie(x, y, game.dice[die], game.die_used[die]);
    }

    DrawText(TextFormat("Pips  W:%d  B:%d",
                        gameCalculatePips(&game, PLAYER_WHITE),
                        gameCalculatePips(&game, PLAYER_BLACK)),
             1045, 204, 15, theme->field);
    DrawText(TextFormat("Off  W:%d  B:%d", game.borne_off[0], game.borne_off[1]),
             1045, 224, 15, theme->field);

    Move possible[96];
    int possible_count = game.phase == GAME_MOVE
        ? rulesGenerateMoves(&game, possible, 96) : 0;
    bool all_dice_used = game.phase == GAME_MOVE && rulesAllDiceUsed(&game);
    drawButton((Rectangle){1045, 244, 190, 44}, "Roll", game.phase == GAME_ROLL);
    drawButton((Rectangle){1045, 298, 190, 44}, "Undo", undo_available && game.phase == GAME_MOVE);
    drawButton((Rectangle){1045, 352, 190, 44},
               possible_count == 0 && !all_dice_used ? "Pass Turn" : "Confirm Turn",
               game.phase == GAME_MOVE && (possible_count == 0 || all_dice_used));
    drawButton((Rectangle){1045, 406, 190, 44}, "Hint", true);
    drawButton((Rectangle){1045, 460, 190, 44}, "Bear Off",
               game.phase == GAME_MOVE && selected_origin >= 0);

    drawButton((Rectangle){1045, 514, 190, 44}, "Settings", true);
    drawButton((Rectangle){1045, 568, 190, 44}, "Menu", true);

    drawWrappedMessage(message, 1045, 620, 205, 14, theme->field);
    if (game.dice_count == 4 && game.phase == GAME_MOVE) {
        DrawText("DOUBLE - 4 uses", 1045, 660, 14, theme->accent);
        for (int i = 0; i < 4; ++i)
            DrawCircle(1054 + i * 18, 690, 6,
                       game.die_used[i] ? Fade(theme->accent, 0.25f) : theme->accent);
    }
}

static void drawLeftPanel(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, BOARD_X, SCREEN_HEIGHT, theme->background);
    DrawText("PLAYERS", 24, 22, 18, theme->accent);

    for (int side = PLAYER_BLACK; side >= PLAYER_WHITE; --side) {
        int y = side == PLAYER_BLACK ? 84 : 386;
        bool active = !game.opening_roll && (int)game.side == side;
        Rectangle card = {16, (float)y, 186, 258};
        DrawRectangleRounded(card, 0.08f, 8,
                             active ? Fade(theme->accent, 0.18f) : theme->panel);
        DrawRectangleRoundedLines(card, 0.08f, 8,
                                  active ? theme->accent : Fade(theme->field, 0.35f));
        DrawText(side == PLAYER_WHITE ? "PLAYER 1 - WHITE" : "PLAYER 2 - BLACK",
                 28, y + 18, 15, theme->field);
        DrawText(active ? "ACTIVE TURN" : "Waiting", 28, y + 48, 14,
                 active ? theme->accent : Fade(theme->field, 0.7f));
        DrawText(TextFormat("Pips: %d", gameCalculatePips(&game, (Player)side)),
                 28, y + 98, 16, theme->field);
        DrawText(TextFormat("On bar: %d", game.bar[side]),
                 28, y + 132, 16, theme->field);
        DrawText(TextFormat("Borne off: %d", game.borne_off[side]),
                 28, y + 166, 16, theme->field);
        DrawText(TextFormat("Match: %d", 0), 28, y + 202, 15, theme->field);
    }
    DrawText("Move toward point 1", 22, 680, 13, theme->field);
}

static void rollDice(void)
{
    int a = GetRandomValue(1, 6);
    int b = GetRandomValue(1, 6);
    if (game.opening_roll) {
        if (a == b) {
            snprintf(message, sizeof(message), "Opening tie (%d-%d). Roll again.", a, b);
            return;
        }
        game.side = a > b ? PLAYER_WHITE : PLAYER_BLACK;
        game.dice_count = 2;
        game.dice[0] = a;
        game.dice[1] = b;
        game.die_used[0] = false;
        game.die_used[1] = false;
        game.opening_roll = false;
        game.phase = GAME_MOVE;
        snprintf(message, sizeof(message), "%s starts with %d and %d.",
                 game.side == PLAYER_WHITE ? "White" : "Black", a, b);
        return;
    }

    game.dice_count = 2;
    if (a == b) {
        game.dice_count = 4;
        game.dice[0] = game.dice[1] = game.dice[2] = game.dice[3] = a;
    } else {
        game.dice[0] = a;
        game.dice[1] = b;
    }
    for (int i = 0; i < 4; ++i) game.die_used[i] = false;
    game.phase = GAME_MOVE;
    snprintf(message, sizeof(message), "Rolled %d and %d.", a, b);
}

static void handleGameInput(void)
{
    Move moves[96];
    int move_count = rulesGenerateMoves(&game, moves, 96);

    if (button((Rectangle){1045,244,190,44}, "Roll", game.phase == GAME_ROLL))
        rollDice();
    if (button((Rectangle){1045,298,190,44}, "Undo",
               undo_available && game.phase == GAME_MOVE)) {
        gameRestore(&game, &undo_snapshot);
        undo_available = false;
        selected_origin = -2;
        snprintf(message, sizeof(message), "Move undone.");
    }
    bool all_dice_used = game.phase == GAME_MOVE && rulesAllDiceUsed(&game);
    bool forced_pass = move_count == 0 && !all_dice_used;
    const char *turn_button = forced_pass ? "Pass Turn" : "Confirm Turn";
    if (button((Rectangle){1045,352,190,44}, turn_button,
               game.phase == GAME_MOVE && (move_count == 0 || all_dice_used))) {
        game.side = game.side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
        game.phase = GAME_ROLL;
        game.dice_count = 0;
        game.turn_moves = 0;
        undo_available = false;
        selected_origin = -2;
        snprintf(message, sizeof(message), forced_pass
                 ? "No legal moves. Turn passed."
                 : "Turn confirmed. Roll for the next player.");
    }
    if (button((Rectangle){1045,406,190,44}, "Hint", true)) {
        if (game.phase != GAME_MOVE) {
            snprintf(message, sizeof(message), "Roll first to get a move hint.");
        } else if (move_count == 0) {
            snprintf(message, sizeof(message), "No legal moves; confirm to pass.");
        } else {
            Move hint = moves[0];
            selected_origin = hint.origin;
            if (hint.destination >= 0)
                snprintf(message, sizeof(message), "Hint: %d to %d with die %d. A legal suggestion, not a guaranteed best move.",
                         hint.origin + 1, hint.destination + 1, hint.die);
            else
                snprintf(message, sizeof(message), "Hint: bear off from %d with die %d.",
                         hint.origin + 1, hint.die);
        }
    }
    if (button((Rectangle){1045,460,190,44}, "Bear Off",
               game.phase == GAME_MOVE && selected_origin >= 0)) {
        bool applied = false;
        for (int i = 0; i < move_count; ++i) {
            if (moves[i].origin == selected_origin && moves[i].destination == -1) {
                applyMove(&moves[i]);
                applied = true;
                break;
            }
        }
        if (!applied)
            snprintf(message, sizeof(message), "No legal bearing-off move from that checker.");
    }
    if (button((Rectangle){1045,514,190,44}, "Settings", true)) {
        preview_theme = theme_id;
        screen = SCREEN_SETTINGS;
    }
    if (button((Rectangle){1045,568,190,44}, "Menu", true))
        screen = SCREEN_MENU;

    if (game.phase != GAME_MOVE) return;
    if (click_available) {
        click_available = false;
        Vector2 mouse = getLogicalMouse();
        BoardHit hit = boardLayoutHitTest(board_layout, mouse.x, mouse.y);
        if (hit.kind == BOARD_HIT_NONE) {
            selected_origin = -2;
            return;
        }
        if (selected_origin == -2) {
            int sign = game.side == PLAYER_WHITE ? 1 : -1;
            int point = hit.kind == BOARD_HIT_POINT
                ? boardLayoutPointIndex(hit.point_number) : -1;
            if (hit.kind == BOARD_HIT_BAR && game.bar[game.side] > 0) {
                selected_origin = -1;
                snprintf(message, sizeof(message), "Checker selected from the bar. Enter first.");
                return;
            }
            if (point < 0 || game.board[point] * sign <= 0) {
                snprintf(message, sizeof(message), "Select one of your checkers.");
                return;
            }
            selected_origin = point;
            snprintf(message, sizeof(message), "Choose a highlighted destination or another checker.");
        } else {
            bool applied = false;
            for (int i = 0; i < move_count; ++i) {
                int clicked_destination = hit.kind == BOARD_HIT_POINT
                    ? boardLayoutPointIndex(hit.point_number) : -2;
                if (moves[i].origin == selected_origin &&
                    moves[i].destination == clicked_destination) {
                    applyMove(&moves[i]);
                    applied = true;
                    break;
                }
            }
            if (!applied && hit.kind == BOARD_HIT_POINT) {
                int point = boardLayoutPointIndex(hit.point_number);
                int sign = game.side == PLAYER_WHITE ? 1 : -1;
                if (point >= 0 && game.board[point] * sign > 0) {
                    selected_origin = point;
                    snprintf(message, sizeof(message), "Source changed. Choose a legal destination.");
                } else {
                    selected_origin = -2;
                    snprintf(message, sizeof(message), "That destination is not legal; selection cleared.");
                }
            } else if (!applied) {
                selected_origin = -2;
                snprintf(message, sizeof(message), "That is not a legal destination.");
            }
        }
    }
}

static void drawMenu(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, Fade(theme->background, 0.78f));
    DrawRectangle(450, 90, 380, 540, Fade(theme->frame, 0.96f));
    DrawRectangleRounded((Rectangle){450,90,380,540}, 0.04f, 8,
                         Fade(theme->panel, 0.96f));
    DrawCircle(487, 149, 24, theme->accent);
    DrawCircle(487, 149, 16, theme->field);
    DrawCircle(487, 149, 5, theme->frame);
    DrawText("TAVLA STUDIO", 524, 124, 32, theme->field);
    DrawText("Interactive Backgammon Simulator", 516, 162, 15, theme->field);
    DrawText("Play. Learn. Analyze.", 565, 184, 17, theme->accent);

    Rectangle r = {500,218,280,42};
    drawButton(r, "New Game", true);
    if (button(r, "New Game", true)) {
        gameReset(&game);
        undo_available = false;
        selected_origin = -2;
        game_started = true;
        strcpy(message, "Roll to begin.");
        screen = SCREEN_GAME;
    }
    r.y += 48; drawButton(r, "Continue Game", game_started);
    if (button(r, "Continue Game", game_started)) screen = SCREEN_GAME;
    r.y += 48; drawButton(r, "Learn to Play", true);
    if (button(r, "Learn to Play", true)) screen = SCREEN_LEARN;
    r.y += 48; drawButton(r, "Challenges (coming later)", false);
    button(r, "Challenges (coming later)", false);
    r.y += 48; drawButton(r, "Statistics (coming later)", false);
    button(r, "Statistics (coming later)", false);
    r.y += 48;
    drawButton(r, "Settings", true);
    if (button(r, "Settings", true)) {
        preview_theme = theme_id;
        screen = SCREEN_SETTINGS;
    }
    r.y += 48; drawButton(r, "About Us", true);
    if (button(r, "About Us", true)) screen = SCREEN_ABOUT;
    r.y += 48; drawButton(r, "Exit", true);
    if (button(r, "Exit", true)) CloseWindow();
}

static void drawLearnScreen(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
    DrawText("Learn to Play", 60, 38, 34, theme->field);
    DrawText("A quick guide to the board and a standard backgammon turn",
             60, 86, 20, theme->accent);

    const char *titles[] = {"1. Direction", "2. Roll and move", "3. Hits and re-entry",
                            "4. Protect a point", "5. Bear off"};
    const char *body[] = {
        "White travels from point 24 toward point 1; Black moves the other way.",
        "Each die is a separate move. Doubles provide four uses of that number.",
        "A lone opposing checker can be hit and must re-enter from the bar.",
        "Two or more checkers make a point safe from an opposing landing.",
        "Move all your checkers into your home board before bearing them off."
    };
    for (int i = 0; i < 5; ++i) {
        int y = 142 + i * 86;
        DrawRectangleRounded((Rectangle){60,(float)y,1120,70}, 0.08f, 8, theme->panel);
        DrawText(titles[i], 82, y + 10, 19, theme->accent);
        DrawText(body[i], 270, y + 13, 17, theme->field);
    }
    DrawText("Interactive exercises are planned; this guide is informational for now.",
             60, 590, 16, theme->field);
    drawButton((Rectangle){1060,640,160,44}, "Back", true);
    if (button((Rectangle){1060,640,160,44}, "Back", true))
        screen = SCREEN_MENU;
}

static void drawAboutScreen(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
    DrawText("About Tavla Studio", 60, 48, 34, theme->field);
    DrawText("Interactive Backgammon Simulator & Strategy Analyzer",
             60, 108, 22, theme->accent);
    DrawText("Built in C11 with raylib 5.5. Designed for offline play and learning.",
             60, 168, 19, theme->field);
    DrawText("Team names, university, department, group number and actual roles:",
             60, 236, 19, theme->field);
    DrawText("Add verified course and contribution details here before presenting.",
             60, 270, 18, theme->field);
    DrawText("No external artwork is required for the procedural board.",
             60, 326, 18, theme->field);
    drawButton((Rectangle){1060,640,160,44}, "Back", true);
    if (button((Rectangle){1060,640,160,44}, "Back", true))
        screen = SCREEN_MENU;
}

static void drawSettings(void)
{
    theme_id = preview_theme;
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
    DrawText("Settings - Appearance", 60, 40, 30, theme->field);
    DrawText("Live preview", 60, 80, 18, theme->accent);

    for (int i = 0; i <= THEME_SCANDINAVIAN; ++i) {
        Rectangle mini = {(float)(60 + i * 238), 130, 200, 120};
        const Theme *preview = themesGet((ThemeId)i);
        DrawRectangleRounded(mini, 0.08f, 8, preview->frame);
        DrawRectangle((int)mini.x + 8, (int)mini.y + 8, 184, 80, preview->field);
        float point_width = 184.0f / 12.0f;
        for (int p = 0; p < 12; ++p) {
            Color color = p % 2 ? preview->point_light : preview->point_dark;
            float left = mini.x + 8 + p * point_width;
            DrawTriangle((Vector2){left,mini.y+8},
                         (Vector2){left+point_width,mini.y+8},
                         (Vector2){left+point_width/2,mini.y+48}, color);
            DrawTriangle((Vector2){left,mini.y+88},
                         (Vector2){left+point_width,mini.y+88},
                         (Vector2){left+point_width/2,mini.y+48}, color);
        }
        DrawRectangle((int)mini.x + 96, (int)mini.y + 8, 8, 80, preview->frame);
        DrawCircle((int)mini.x + 30, (int)mini.y + 28, 8, preview->white_checker);
        DrawCircle((int)mini.x + 30, (int)mini.y + 68, 8, preview->black_checker);
        DrawText(themesName((ThemeId)i), (int)mini.x + 8, (int)mini.y + 96, 13, preview->field);
        if (i == THEME_ROYAL_WALNUT)
            DrawText("DEFAULT", (int)mini.x + 136, (int)mini.y + 96, 11, preview->accent);
        if ((ThemeId)i == applied_theme)
            DrawText("APPLIED", (int)mini.x + 8, (int)mini.y + 78, 10, preview->accent);
        if (preview_theme == (ThemeId)i)
            DrawRectangleLinesEx(mini, 3, preview->accent);
        if (consumeClick(mini))
            preview_theme = (ThemeId)i;
    }

    theme_id = preview_theme;
    theme = themesGet(theme_id);
    DrawRectangle(60, 280, 1160, 250, theme->field);
    DrawRectangle(60, 280, 1160, 250, Fade(theme->frame, 0.12f));
    DrawText(TextFormat("Preview: %s", themesName(theme_id)), 90, 310, 24, theme->frame);
    DrawRectangle(90, 352, 1020, 154, theme->frame);
    DrawRectangle(100, 362, 1000, 134, theme->field);
    float width = 1000.0f / 12.0f;
    for (int p = 0; p < 12; ++p) {
        float x = 100 + p * width;
        Color color = p % 2 ? theme->point_light : theme->point_dark;
        DrawTriangle((Vector2){x,362}, (Vector2){x+width,362},
                     (Vector2){x+width/2,428}, color);
        DrawTriangle((Vector2){x,496}, (Vector2){x+width,496},
                     (Vector2){x+width/2,428}, color);
    }
    DrawRectangle(580, 362, 40, 134, theme->frame);
    DrawCircle(180, 400, 18, theme->black_checker);
    DrawCircle(200, 400, 18, theme->white_checker);
    DrawCircle(1060, 456, 18, theme->white_checker);
    DrawCircle(1080, 456, 18, theme->black_checker);

    DrawText(settings_message, 60, 610, 16, theme->accent);
    drawButton((Rectangle){90,550,180,44}, "Apply", true);
    drawButton((Rectangle){280,550,180,44}, "Cancel", true);
    drawButton((Rectangle){470,550,220,44}, "Restore Defaults", true);
    drawButton((Rectangle){1060,610,160,44}, "Back", true);
    if (button((Rectangle){90,550,180,44}, "Apply", true)) {
        applied_theme = preview_theme;
        theme_id = applied_theme;
        snprintf(settings_message, sizeof(settings_message),
                 saveThemePreference(applied_theme)
                    ? "Theme preference saved."
                    : "Theme applied, but preference could not be saved.");
    }
    if (button((Rectangle){280,550,180,44}, "Cancel", true)) {
        preview_theme = applied_theme;
        theme_id = applied_theme;
    }
    if (button((Rectangle){470,550,220,44}, "Restore Defaults", true)) {
        preview_theme = THEME_ROYAL_WALNUT;
        applied_theme = THEME_ROYAL_WALNUT;
        theme_id = THEME_ROYAL_WALNUT;
        snprintf(settings_message, sizeof(settings_message),
                 saveThemePreference(applied_theme)
                    ? "Royal Walnut restored and saved."
                    : "Royal Walnut applied, but preference could not be saved.");
    }
    if (button((Rectangle){1060,610,160,44}, "Back", true)) {
        preview_theme = applied_theme;
        theme_id = applied_theme;
        screen = SCREEN_MENU;
    }
}

int main(void)
{
    SetConfigFlags(FLAG_WINDOW_RESIZABLE);
    InitWindow(SCREEN_WIDTH, SCREEN_HEIGHT, "Tavla Studio");
    SetWindowMinSize(960, 540);
    SetTargetFPS(60);
    SetRandomSeed((unsigned)GetTime());
    board_layout = boardLayoutDefault();
    logical_canvas = LoadRenderTexture(SCREEN_WIDTH, SCREEN_HEIGHT);
    SetTextureFilter(logical_canvas.texture, TEXTURE_FILTER_BILINEAR);
    theme_id = loadThemePreference();
    applied_theme = theme_id;
    preview_theme = theme_id;
    welcome_start = GetTime();
    gameReset(&game);

    while (!WindowShouldClose()) {
        mouse_position = GetMousePosition();
        click_available = IsMouseButtonPressed(MOUSE_LEFT_BUTTON);
        if (IsKeyPressed(KEY_F3))
            debug_overlay = !debug_overlay;
        if (screen == SCREEN_GAME && IsKeyPressed(KEY_ESCAPE))
            selected_origin = -2;
        if (screen == SCREEN_GAME)
            handleGameInput();

        BeginTextureMode(logical_canvas);
        if (screen == SCREEN_WELCOME) {
            float elapsed = (float)(GetTime() - welcome_start);
            const Theme *theme = themesGet(theme_id);
            DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
            float alpha = elapsed < 0.8f ? 1.0f - elapsed / 0.8f : 0.0f;
            DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT,
                          Fade(theme->background, alpha * 0.35f));
            DrawText("TAVLA STUDIO", 450, 280, 44, theme->field);
            DrawText("Play. Learn. Analyze.", 520, 340, 24, theme->accent);
            if (elapsed > 1.8f || IsKeyPressed(KEY_ENTER) || IsKeyPressed(KEY_ESCAPE))
                screen = SCREEN_MENU;
        } else if (screen == SCREEN_MENU) {
            drawBoard();
            drawLeftPanel();
            drawMenu();
        } else if (screen == SCREEN_GAME) {
            drawBoard();
            drawLeftPanel();
            drawSidePanels();
        } else if (screen == SCREEN_SETTINGS) {
            drawSettings();
        } else if (screen == SCREEN_LEARN) {
            drawLearnScreen();
        } else if (screen == SCREEN_ABOUT) {
            drawAboutScreen();
        } else if (screen == SCREEN_RESULTS) {
            const Theme *theme = themesGet(theme_id);
            DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
            DrawText("GAME COMPLETE", 440, 220, 42, theme->accent);
            DrawText(message, 450, 300, 24, theme->field);
            drawButton((Rectangle){430,390,190,52}, "Rematch", true);
            drawButton((Rectangle){660,390,190,52}, "Main Menu", true);
            if (button((Rectangle){430,390,190,52}, "Rematch", true)) {
                gameReset(&game);
                undo_available = false;
                game_started = true;
                screen = SCREEN_GAME;
                snprintf(message, sizeof(message), "Opening roll.");
            }
            if (button((Rectangle){660,390,190,52}, "Main Menu", true))
                screen = SCREEN_MENU;
        }
        EndTextureMode();

        float scale_x = (float)GetScreenWidth() / SCREEN_WIDTH;
        float scale_y = (float)GetScreenHeight() / SCREEN_HEIGHT;
        float scale = scale_x < scale_y ? scale_x : scale_y;
        Rectangle destination = {
            ((float)GetScreenWidth() - SCREEN_WIDTH * scale) / 2.0f,
            ((float)GetScreenHeight() - SCREEN_HEIGHT * scale) / 2.0f,
            SCREEN_WIDTH * scale,
            SCREEN_HEIGHT * scale
        };
        Rectangle source = {0, 0, SCREEN_WIDTH, -SCREEN_HEIGHT};

        BeginDrawing();
        ClearBackground(BLACK);
        DrawTexturePro(logical_canvas.texture, source, destination,
                       (Vector2){0, 0}, 0, WHITE);
        EndDrawing();
    }
    UnloadRenderTexture(logical_canvas);
    CloseWindow();
    return 0;
}

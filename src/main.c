#include "raylib.h"
#include "game.h"
#include "rules.h"
#include "themes.h"
#include <stdio.h>
#include <string.h>

#define SCREEN_WIDTH 1280
#define SCREEN_HEIGHT 720
#define BOARD_X 218
#define BOARD_WIDTH 806

typedef enum { SCREEN_WELCOME, SCREEN_MENU, SCREEN_GAME, SCREEN_SETTINGS } Screen;

static Screen screen = SCREEN_WELCOME;
static ThemeId theme_id = THEME_ROYAL_WALNUT;
static ThemeId preview_theme = THEME_ROYAL_WALNUT;
static GameState game;
static GameSnapshot undo_snapshot;
static bool undo_available = false;
static int selected_origin = -2;
static double welcome_start;
static char message[128] = "Roll to begin.";

static bool pointInside(Rectangle r, Vector2 p)
{
    return p.x >= r.x && p.x <= r.x + r.width &&
           p.y >= r.y && p.y <= r.y + r.height;
}

static void drawButton(Rectangle r, const char *text, bool enabled)
{
    const Theme *theme = themesGet(theme_id);
    bool hover = pointInside(r, GetMousePosition()) && enabled;
    Color fill = enabled ? (hover ? theme->accent : theme->panel) : Fade(theme->panel, 0.55f);
    DrawRectangleRounded(r, 0.12f, 8, fill);
    DrawRectangleRoundedLines(r, 0.12f, 8, enabled ? theme->accent : Fade(theme->accent, 0.35f));
    int width = MeasureText(text, 20);
    DrawText(text, (int)(r.x + (r.width - width) / 2), (int)(r.y + 12), 20,
             enabled ? theme->field : Fade(theme->field, 0.45f));
}

static bool button(Rectangle r, const char *text, bool enabled)
{
    drawButton(r, text, enabled);
    return enabled && IsMouseButtonPressed(MOUSE_LEFT_BUTTON) &&
           pointInside(r, GetMousePosition());
}

static int pointAtMouse(Vector2 mouse)
{
    float half = BOARD_WIDTH / 2.0f;
    if (mouse.x < BOARD_X || mouse.x >= BOARD_X + BOARD_WIDTH)
        return -2;
    if (mouse.x >= BOARD_X + 352 && mouse.x <= BOARD_X + 454)
        return -2;

    int column;
    if (mouse.x < BOARD_X + half)
        column = (int)((mouse.x - BOARD_X) / (352.0f / 6.0f));
    else
        column = 6 + (int)((mouse.x - (BOARD_X + half + 102)) / (352.0f / 6.0f));

    if (column < 0 || column > 11) return -2;
    if (mouse.y < 360) {
        if (column < 6) return 12 + column;
        return 18 + (column - 6);
    }
    if (mouse.y >= 360) {
        if (column < 6) return 11 - column;
        return 5 - (column - 6);
    }
    return -2;
}

static void drawPoint(int index, int x, int y, int width, int height, bool top)
{
    const Theme *theme = themesGet(theme_id);
    Color color = ((index / 6) % 2 == (index % 2)) ? theme->point_light : theme->point_dark;
    if (top) {
        DrawTriangle((Vector2){(float)x,(float)y},
                     (Vector2){(float)x+width,(float)y},
                     (Vector2){(float)x+width/2,(float)y+height}, color);
    } else {
        DrawTriangle((Vector2){(float)x,(float)y},
                     (Vector2){(float)x+width,(float)y},
                     (Vector2){(float)x+width/2,(float)y-height}, color);
    }
    DrawTriangleLines((Vector2){(float)x,(float)y},
                      (Vector2){(float)x+width,(float)y},
                      (Vector2){(float)x+width/2,(float)y+(top ? height : -height)},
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

static void drawBoard(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, BOARD_X, SCREEN_HEIGHT, theme->background);
    DrawRectangle(BOARD_X, 0, BOARD_WIDTH, SCREEN_HEIGHT, theme->frame);
    DrawRectangle(BOARD_X + 12, 12, BOARD_WIDTH - 24, SCREEN_HEIGHT - 24, theme->field);
    DrawRectangle(BOARD_X + 352, 12, 102, 696, theme->frame);

    float point_width = 352.0f / 6.0f;
    for (int col = 0; col < 6; ++col) {
        int left_index = 12 + col;
        int right_index = 18 + col;
        drawPoint(left_index, (int)(BOARD_X + col * point_width), 12, (int)point_width, 300, true);
        drawPoint(right_index, (int)(BOARD_X + 454 + col * point_width), 12, (int)point_width, 300, true);

        int bottom_left_index = 11 - col;
        int bottom_right_index = 5 - col;
        drawPoint(bottom_left_index, (int)(BOARD_X + col * point_width), 708, (int)point_width, 300, false);
        drawPoint(bottom_right_index, (int)(BOARD_X + 454 + col * point_width), 708, (int)point_width, 300, false);
    }

    for (int i = 0; i < BOARD_POINTS; ++i) {
        int col;
        bool top = i >= 12;
        if (top) {
            col = i - 12;
            if (col >= 6) col = col - 6;
        } else {
            col = i;
        }
        int x;
        if (i >= 12 && i <= 17) x = (int)(BOARD_X + (i - 12 + 0.5f) * point_width);
        else if (i >= 18) x = (int)(BOARD_X + 454 + (i - 18 + 0.5f) * point_width);
        else if (i >= 6 && i <= 11) x = (int)(BOARD_X + (11 - i + 0.5f) * point_width);
        else x = (int)(BOARD_X + 454 + (5 - i + 0.5f) * point_width);

        int abs_count = game.board[i] < 0 ? -game.board[i] : game.board[i];
        int visible = abs_count > 5 ? 5 : abs_count;
        for (int stack = 0; stack < visible; ++stack)
            drawChecker(i, stack, x, top ? 12 : 708, top);
        if (abs_count > 5)
            DrawText(TextFormat("%d", abs_count), x - 8, top ? 195 : 505, 16, theme->accent);
    }

    DrawText("13 14 15 16 17 18      19 20 21 22 23 24", BOARD_X + 20, 325, 14, theme->frame);
    DrawText("12 11 10  9  8  7       6  5  4  3  2  1", BOARD_X + 20, 350, 14, theme->frame);

    DrawRectangle(BOARD_X + 362, 330, 82, 55, theme->accent);
    DrawText(TextFormat("BAR  W:%d  B:%d", game.bar[0], game.bar[1]),
             BOARD_X + 368, 338, 12, theme->frame);
}

static void drawSidePanels(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(1024, 0, 256, SCREEN_HEIGHT, theme->background);
    DrawText("Tavla Studio", 1045, 24, 24, theme->field);
    DrawText(game.side == PLAYER_WHITE ? "WHITE TO MOVE" : "BLACK TO MOVE",
             1045, 64, 20, theme->accent);

    char dice_text[32] = "Dice:";
    for (int i = 0; i < game.dice_count; ++i) {
        char part[8];
        snprintf(part, sizeof(part), " %d%s", game.dice[i], game.die_used[i] ? "(x)" : "");
        strcat(dice_text, part);
    }
    DrawText(dice_text, 1045, 108, 18, theme->field);
    DrawText(TextFormat("Pips  W:%d  B:%d",
                        gameCalculatePips(&game, PLAYER_WHITE),
                        gameCalculatePips(&game, PLAYER_BLACK)),
             1045, 140, 16, theme->field);
    DrawText(TextFormat("Off  W:%d  B:%d", game.borne_off[0], game.borne_off[1]),
             1045, 166, 16, theme->field);

    drawButton((Rectangle){1045, 220, 190, 44}, "Roll", game.phase == GAME_ROLL);
    drawButton((Rectangle){1045, 274, 190, 44}, "Undo", undo_available && game.phase == GAME_MOVE);
    drawButton((Rectangle){1045, 328, 190, 44}, "Confirm",
               game.phase == GAME_MOVE && rulesAllDiceUsed(&game));
    drawButton((Rectangle){1045, 382, 190, 44}, "Hint", game.phase == GAME_MOVE);
    drawButton((Rectangle){1045, 436, 190, 44}, "Settings", true);

    DrawText(message, 1045, 500, 14, theme->field);
}

static void rollDice(void)
{
    game.dice_count = 2;
    int a = GetRandomValue(1, 6);
    int b = GetRandomValue(1, 6);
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

    if (button((Rectangle){1045,220,190,44}, "Roll", game.phase == GAME_ROLL))
        rollDice();
    if (button((Rectangle){1045,274,190,44}, "Undo",
               undo_available && game.phase == GAME_MOVE)) {
        gameRestore(&game, &undo_snapshot);
        undo_available = false;
        selected_origin = -2;
        snprintf(message, sizeof(message), "Move undone.");
    }
    if (button((Rectangle){1045,328,190,44}, "Confirm",
               game.phase == GAME_MOVE && rulesAllDiceUsed(&game))) {
        game.side = game.side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
        game.phase = GAME_ROLL;
        undo_available = false;
        selected_origin = -2;
        snprintf(message, sizeof(message), "Turn confirmed.");
    }
    if (button((Rectangle){1045,436,190,44}, "Settings", true))
        screen = SCREEN_SETTINGS;

    if (game.phase != GAME_MOVE) return;
    if (IsMouseButtonPressed(MOUSE_LEFT_BUTTON)) {
        Vector2 mouse = GetMousePosition();
        int point = pointAtMouse(mouse);
        if (point == -2) {
            selected_origin = -2;
            return;
        }
        if (selected_origin == -2) {
            int sign = game.side == PLAYER_WHITE ? 1 : -1;
            if ((game.bar[game.side] > 0 && point != -1) ||
                game.board[point] * sign <= 0) {
                snprintf(message, sizeof(message), "Select one of your checkers.");
                return;
            }
            selected_origin = point;
            snprintf(message, sizeof(message), "Choose a highlighted destination.");
        } else {
            bool applied = false;
            for (int i = 0; i < move_count; ++i) {
                if (moves[i].origin == selected_origin && moves[i].destination == point) {
                    gameSnapshot(&game, &undo_snapshot);
                    undo_available = true;
                    applied = rulesApplyMove(&game, &moves[i]);
                    if (applied) snprintf(message, sizeof(message),
                                          "Move applied. %d left.", gameCalculatePips(&game, game.side));
                    selected_origin = -2;
                    break;
                }
            }
            if (!applied)
                snprintf(message, sizeof(message), "That destination is not legal.");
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
    DrawText("TAVLA STUDIO", 512, 128, 34, theme->field);
    DrawText("Play. Learn. Analyze.", 550, 170, 18, theme->accent);

    Rectangle r = {500,220,280,44};
    if (button(r, "New Game", true)) {
        gameReset(&game);
        undo_available = false;
        selected_origin = -2;
        strcpy(message, "Roll to begin.");
        screen = SCREEN_GAME;
    }
    r.y += 54; button(r, "Continue Game", false);
    r.y += 54; if (button(r, "Learn to Play", true)) screen = SCREEN_SETTINGS;
    r.y += 54; button(r, "Challenges", false);
    r.y += 54; if (button(r, "Settings", true)) screen = SCREEN_SETTINGS;
    r.y += 54; button(r, "About Us", false);
    r.y += 54; if (button(r, "Exit", true)) CloseWindow();
}

static void drawSettings(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
    DrawText("Settings - Appearance", 60, 40, 30, theme->field);
    DrawText("Live preview", 60, 80, 18, theme->accent);

    for (int i = 0; i <= THEME_SCANDINAVIAN; ++i) {
        Rectangle mini = {(float)(60 + i * 238), 130, 200, 120};
        const Theme *preview = themesGet((ThemeId)i);
        DrawRectangleRounded(mini, 0.08f, 8, preview->frame);
        for (int p = 0; p < 12; ++p) {
            int px = (int)(mini.x + 18 + p * 14);
            DrawRectangle(px, (int)(mini.y + 22), 8, 72,
                          p % 2 ? preview->point_light : preview->point_dark);
        }
        DrawText(themesName((ThemeId)i), (int)mini.x + 10, (int)mini.y + 92, 14, preview->field);
        if (i == THEME_ROYAL_WALNUT)
            DrawText("DEFAULT", (int)mini.x + 118, (int)mini.y + 92, 12, preview->accent);
        if (IsMouseButtonPressed(MOUSE_LEFT_BUTTON) && pointInside(mini, GetMousePosition()))
            preview_theme = (ThemeId)i;
    }

    theme_id = preview_theme;
    theme = themesGet(theme_id);
    DrawRectangle(60, 280, 1160, 250, theme->field);
    DrawRectangle(60, 280, 1160, 250, Fade(theme->frame, 0.12f));
    DrawText(TextFormat("Preview: %s", themesName(theme_id)), 90, 310, 24, theme->frame);
    drawButton((Rectangle){90,410,180,44}, "Apply", true);
    drawButton((Rectangle){280,410,180,44}, "Cancel", true);
    drawButton((Rectangle){470,410,220,44}, "Restore Defaults", true);
    drawButton((Rectangle){1060,610,160,44}, "Back", true);

    if (IsMouseButtonPressed(MOUSE_LEFT_BUTTON)) {
        Vector2 p = GetMousePosition();
        if (pointInside((Rectangle){90,410,180,44}, p))
            theme_id = preview_theme;
        if (pointInside((Rectangle){280,410,180,44}, p))
            preview_theme = theme_id;
        if (pointInside((Rectangle){470,410,220,44}, p)) {
            theme_id = THEME_ROYAL_WALNUT;
            preview_theme = THEME_ROYAL_WALNUT;
        }
        if (pointInside((Rectangle){1060,610,160,44}, p))
            screen = SCREEN_MENU;
    }
}

int main(void)
{
    SetConfigFlags(FLAG_WINDOW_RESIZABLE);
    InitWindow(SCREEN_WIDTH, SCREEN_HEIGHT, "Tavla Studio");
    SetTargetFPS(60);
    SetRandomSeed((unsigned)GetTime());
    welcome_start = GetTime();
    gameReset(&game);

    while (!WindowShouldClose()) {
        if (screen == SCREEN_GAME)
            handleGameInput();

        BeginDrawing();
        if (screen == SCREEN_WELCOME) {
            float elapsed = (float)(GetTime() - welcome_start);
            const Theme *theme = themesGet(theme_id);
            DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
            float alpha = elapsed < 0.8f ? 1.0f - elapsed / 0.8f : 0.0f;
            (void)alpha;
            DrawText("TAVLA STUDIO", 450, 280, 44, theme->field);
            DrawText("Play. Learn. Analyze.", 520, 340, 24, theme->accent);
            if (elapsed > 1.8f || IsKeyPressed(KEY_ENTER) || IsKeyPressed(KEY_ESCAPE))
                screen = SCREEN_MENU;
        } else if (screen == SCREEN_MENU) {
            drawBoard();
            drawMenu();
        } else if (screen == SCREEN_GAME) {
            drawBoard();
            drawSidePanels();
        } else {
            drawSettings();
        }
        EndDrawing();
    }
    CloseWindow();
    return 0;
}

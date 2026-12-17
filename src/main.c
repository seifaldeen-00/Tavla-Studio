#include "raylib.h"
#include "game.h"
#include "rules.h"
#include "themes.h"
#include "board_layout.h"
#include "computer.h"
#include <stdio.h>
#include <string.h>

#ifndef __EMSCRIPTEN__
#include <errno.h>
#include <stdlib.h>
#ifdef _WIN32
#include <direct.h>
#endif
#endif

#ifdef __EMSCRIPTEN__
#include <emscripten.h>

EM_JS(int, browserSaveThemePreference, (int id), {
    try {
        localStorage.setItem("tavla.theme.v1", String(id));
        return 1;
    } catch (error) {
        console.error("Could not save Tavla Studio theme preference.", error);
        return 0;
    }
})

EM_JS(int, browserLoadThemePreference, (void), {
    try {
        const value = localStorage.getItem("tavla.theme.v1");
        if (value === null) return -1;
        const id = Number(value);
        return Number.isInteger(id) && id >= 0 && id <= 4 ? id : -1;
    } catch (error) {
        console.error("Could not load Tavla Studio theme preference.", error);
        return -1;
    }
})
#endif

#define SCREEN_WIDTH 1280
#define SCREEN_HEIGHT 720
#define BOARD_X 218
#define BOARD_WIDTH 806
#define AI_MAX_TURNS 4096
#define AI_MOVE_DELAY_SECONDS 0.9f
#define MAX_CHECKER_ACTIONS RULES_MAX_TURN_MOVES

typedef enum {
    SCREEN_WELCOME, SCREEN_MENU, SCREEN_SETUP, SCREEN_GAME, SCREEN_SETTINGS,
    SCREEN_LEARN, SCREEN_ABOUT, SCREEN_RESULTS
} Screen;

typedef enum { MODE_LOCAL, MODE_HUMAN_VS_AI } GameMode;
typedef enum { AI_EASY, AI_MEDIUM, AI_HARD } AIDifficulty;
typedef enum { AI_IDLE, AI_THINKING, AI_MOVING, AI_ERROR } AIState;
typedef struct {
    Move moves[RULES_MAX_TURN_MOVES];
    int count;
    int total;
} CheckerAction;

static Screen screen = SCREEN_WELCOME;
static ThemeId theme_id = THEME_ROYAL_WALNUT;
static ThemeId applied_theme = THEME_ROYAL_WALNUT;
static ThemeId preview_theme = THEME_ROYAL_WALNUT;
static GameMode game_mode = MODE_LOCAL;
static GameMode setup_mode = MODE_LOCAL;
static AIDifficulty difficulty = AI_MEDIUM;
static AIDifficulty setup_difficulty = AI_MEDIUM;
static Player human_side = PLAYER_WHITE;
static Player setup_human_side = PLAYER_WHITE;
static Player ai_side = PLAYER_BLACK;
static GameState game;
static GameSnapshot undo_snapshot;
static Turn legal_turn_cache[AI_MAX_TURNS];
static Turn ai_plan;
static ComputerScore ai_score;
static size_t ai_turn_count;
static size_t legal_turn_count;
static GameState cached_game;
static RulesTurnStatus legal_turn_status = RULES_TURNS_INVALID_INPUT;
static int ai_move_index;
static float ai_timer;
static uint32_t ai_random_state = 1;
static AIState ai_state = AI_IDLE;
static bool ai_has_score;
static bool undo_available = false;
static int selected_origin = -2;
static int selected_action = -1;
static double welcome_start;
static char message[128] = "Roll to begin.";
static char settings_message[128] = "";
static BoardLayout board_layout;
static RenderTexture2D logical_canvas;
static Vector2 mouse_position;
static bool click_available;
static bool debug_overlay;
static bool game_started;
#ifdef __EMSCRIPTEN__
static bool web_paused;
#endif

static uint32_t aiRandom(void *context)
{
    uint32_t *state = (uint32_t *)context;
    uint32_t value = *state;
    value ^= value << 13;
    value ^= value >> 17;
    value ^= value << 5;
    if (value == 0) value = UINT32_C(0x9e3779b9);
    *state = value;
    return value;
}

static bool isComputerTurn(void)
{
    return game_mode == MODE_HUMAN_VS_AI && game.side == ai_side;
}

static bool isHumanTurn(void)
{
    return !isComputerTurn();
}

static bool sameGamePosition(const GameState *left, const GameState *right)
{
    if (left->side != right->side || left->dice_count != right->dice_count ||
        left->phase != right->phase || left->turn_moves != right->turn_moves ||
        left->opening_roll != right->opening_roll)
        return false;
    for (int i = 0; i < BOARD_POINTS; ++i)
        if (left->board[i] != right->board[i]) return false;
    for (int side = PLAYER_WHITE; side <= PLAYER_BLACK; ++side)
        if (left->bar[side] != right->bar[side] ||
            left->borne_off[side] != right->borne_off[side])
            return false;
    for (int i = 0; i < 4; ++i)
        if (left->dice[i] != right->dice[i] ||
            left->die_used[i] != right->die_used[i])
            return false;
    return true;
}

static RulesTurnStatus refreshLegalTurnCache(void)
{
    if (sameGamePosition(&game, &cached_game) &&
        legal_turn_status != RULES_TURNS_INVALID_INPUT)
        return legal_turn_status;

    cached_game = game;
    legal_turn_count = 0;
    legal_turn_status = rulesGenerateTurns(&game, legal_turn_cache,
                                            AI_MAX_TURNS, &legal_turn_count);
    return legal_turn_status;
}

static int getCheckerActions(int origin, CheckerAction *actions, int capacity)
{
    if (!actions || capacity <= 0 || origin < -1 ||
        refreshLegalTurnCache() != RULES_TURNS_READY)
        return 0;

    int count = 0;
    for (size_t turn = 0; turn < legal_turn_count; ++turn) {
        const Turn *legal_turn = &legal_turn_cache[turn];
        if (legal_turn->count == 0 || legal_turn->moves[0].origin != origin)
            continue;

        CheckerAction action = {0};
        for (int step = 0; step < legal_turn->count; ++step) {
            Move move = legal_turn->moves[step];
            if (step > 0 &&
                (action.moves[step - 1].destination < 0 ||
                 move.origin != action.moves[step - 1].destination))
                break;

            action.moves[step] = move;
            action.count = step + 1;
            action.total += move.die;

            bool duplicate = false;
            for (int i = 0; i < count; ++i) {
                if (actions[i].count == action.count &&
                    actions[i].total == action.total &&
                    actions[i].moves[action.count - 1].destination ==
                        move.destination) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate && count < capacity)
                actions[count++] = action;
        }
    }

    for (int i = 1; i < count; ++i) {
        CheckerAction value = actions[i];
        int j = i;
        while (j > 0 &&
               (actions[j - 1].count > value.count ||
                (actions[j - 1].count == value.count &&
                 actions[j - 1].total > value.total))) {
            actions[j] = actions[j - 1];
            --j;
        }
        actions[j] = value;
    }
    return count;
}

static void setSelectedOrigin(int origin)
{
    selected_origin = origin;
    selected_action = -1;
}

static void formatActionLabel(const CheckerAction *action, char *text, size_t size)
{
    if (action->count == 1) {
        snprintf(text, size, "%d", action->total);
    } else if (action->count == 2) {
        snprintf(text, size, "%d=%d+%d", action->total,
                 action->moves[0].die, action->moves[1].die);
    } else {
        snprintf(text, size, "%d=%dx%d", action->total,
                 action->moves[0].die, action->count);
    }
}

static void formatMoveDescription(const Move *move, char *text, size_t size)
{
    char from[16];
    char to[16];
    if (move->origin < 0)
        snprintf(from, sizeof(from), "bar");
    else
        snprintf(from, sizeof(from), "%d", move->origin + 1);
    if (move->destination < 0)
        snprintf(to, sizeof(to), "off");
    else
        snprintf(to, sizeof(to), "%d", move->destination + 1);
    snprintf(text, size, "%s to %s using %d", from, to, move->die);
}

#ifndef __EMSCRIPTEN__
static bool getSettingsPath(char *path, size_t size)
{
#ifdef _WIN32
    const char *app_data = getenv("APPDATA");
    if (!app_data || app_data[0] == '\0')
        return false;

    char directory[1024];
    int directory_length = snprintf(directory, sizeof(directory),
                                    "%s\\Tavla Studio", app_data);
    if (directory_length < 0 || (size_t)directory_length >= sizeof(directory))
        return false;
    if (_mkdir(directory) != 0 && errno != EEXIST)
        return false;

    int path_length = snprintf(path, size, "%s\\settings.dat", directory);
    return path_length >= 0 && (size_t)path_length < size;
#else
    int path_length = snprintf(path, size, "settings.dat");
    return path_length >= 0 && (size_t)path_length < size;
#endif
}
#endif

static bool saveThemePreference(ThemeId id)
{
#ifdef __EMSCRIPTEN__
    return browserSaveThemePreference((int)id) != 0;
#else
    char path[1024];
    if (!getSettingsPath(path, sizeof(path))) {
        TraceLog(LOG_WARNING, "SETTINGS: Could not resolve a writable user settings path.");
        return false;
    }
    FILE *file = fopen(path, "w");
    if (!file) {
        TraceLog(LOG_WARNING, "SETTINGS: Could not open %s for writing.", path);
        return false;
    }
    int written = fprintf(file, "1 %d\n", (int)id);
    int closed = fclose(file);
    if (written < 0 || closed != 0)
        TraceLog(LOG_WARNING, "SETTINGS: Could not finish writing %s.", path);
    return written >= 0 && closed == 0;
#endif
}

static ThemeId loadThemePreference(void)
{
#ifdef __EMSCRIPTEN__
    int id = browserLoadThemePreference();
    if (id < THEME_ROYAL_WALNUT || id > THEME_SCANDINAVIAN)
        return THEME_ROYAL_WALNUT;
    return (ThemeId)id;
#else
    char path[1024];
    if (!getSettingsPath(path, sizeof(path))) {
        TraceLog(LOG_WARNING, "SETTINGS: Could not resolve a user settings path.");
        return THEME_ROYAL_WALNUT;
    }
    int version;
    int id;
    FILE *file = fopen(path, "r");
    bool legacy_preference = false;
    if (!file && errno == ENOENT) {
        file = fopen("settings.dat", "r");
        legacy_preference = file != NULL;
    }
    if (!file) {
        if (errno != ENOENT)
            TraceLog(LOG_WARNING, "SETTINGS: Could not read saved theme preference.");
        return THEME_ROYAL_WALNUT;
    }
    int parsed = fscanf(file, "%d %d", &version, &id);
    fclose(file);
    if (parsed != 2 || version != 1 || id < THEME_ROYAL_WALNUT ||
        id > THEME_SCANDINAVIAN)
        return THEME_ROYAL_WALNUT;
    if (legacy_preference && !saveThemePreference((ThemeId)id))
        TraceLog(LOG_WARNING, "SETTINGS: Could not migrate the saved theme to the user profile.");
    return (ThemeId)id;
#endif
}

#ifdef __EMSCRIPTEN__
EMSCRIPTEN_KEEPALIVE int tavlaWebSetTheme(int id)
{
    if (id < THEME_ROYAL_WALNUT || id > THEME_SCANDINAVIAN)
        return -1;

    theme_id = (ThemeId)id;
    applied_theme = theme_id;
    preview_theme = theme_id;
    return saveThemePreference(theme_id) ? 0 : 1;
}

EMSCRIPTEN_KEEPALIVE int tavlaWebStartGame(int mode, int side, int selected_difficulty)
{
    if ((mode != MODE_LOCAL && mode != MODE_HUMAN_VS_AI) ||
        (side != PLAYER_WHITE && side != PLAYER_BLACK) ||
        selected_difficulty < AI_EASY || selected_difficulty > AI_HARD)
        return -1;

    game_mode = (GameMode)mode;
    difficulty = (AIDifficulty)selected_difficulty;
    human_side = (Player)side;
    ai_side = human_side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
    gameReset(&game);
    undo_available = false;
    setSelectedOrigin(-2);
    ai_state = AI_IDLE;
    ai_timer = 0.4f;
    ai_turn_count = 0;
    ai_move_index = 0;
    ai_has_score = false;
    game_started = true;
    web_paused = false;
    snprintf(message, sizeof(message), "Opening roll: each side rolls one die.");
    screen = SCREEN_GAME;
    return 0;
}

EMSCRIPTEN_KEEPALIVE int tavlaWebSetPaused(int paused)
{
    if (paused != 0 && paused != 1)
        return -1;
    web_paused = paused != 0;
    return 0;
}
#endif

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
    setSelectedOrigin(-2);
    if (game.phase == GAME_OVER) {
        screen = SCREEN_RESULTS;
        game_started = false;
        snprintf(message, sizeof(message), "%s wins!",
                 side == PLAYER_WHITE ? "White" : "Black");
    }
}

static void applyCheckerAction(const CheckerAction *action)
{
    if (!action || action->count < 1 ||
        action->count > RULES_MAX_TURN_MOVES)
        return;
    if (action->count == 1) {
        applyMove(&action->moves[0]);
        return;
    }

    Player side = game.side;
    gameSnapshot(&game, &undo_snapshot);
    undo_available = true;
    for (int i = 0; i < action->count; ++i) {
        if (!rulesApplyMove(&game, &action->moves[i])) {
            gameRestore(&game, &undo_snapshot);
            undo_available = false;
            snprintf(message, sizeof(message),
                     "Combined move failed validation; no part was applied.");
            return;
        }
    }

    char dice[32] = "";
    for (int i = 0; i < action->count; ++i) {
        size_t used = strlen(dice);
        snprintf(dice + used, sizeof(dice) - used, "%s%d",
                 i == 0 ? "" : "+", action->moves[i].die);
    }
    int from = action->moves[0].origin;
    int destination = action->moves[action->count - 1].destination;
    if (destination < 0) {
        char from_label[16];
        if (from >= 0)
            snprintf(from_label, sizeof(from_label), "%d", from + 1);
        else
            snprintf(from_label, sizeof(from_label), "the bar");
        snprintf(message, sizeof(message),
                 "%s bore off from %s using %s (%d steps total).",
                 side == PLAYER_WHITE ? "White" : "Black",
                 from_label, dice, action->total);
    } else {
        snprintf(message, sizeof(message),
                 "%s moved %d to %d using %s (%d steps total).",
                 side == PLAYER_WHITE ? "White" : "Black",
                 from + 1, destination + 1, dice, action->total);
    }
    setSelectedOrigin(-2);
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

static void drawMoveChoice(Rectangle r, const char *text, bool enabled,
                           bool selected)
{
    const Theme *theme = themesGet(theme_id);
    bool hover = pointInside(r, getLogicalMouse()) && enabled;
    Color fill = selected ? theme->accent :
        (enabled ? (hover ? theme->accent : theme->panel) : Fade(theme->panel, 0.55f));
    DrawRectangleRounded(r, 0.12f, 6, fill);
    DrawRectangleRoundedLines(r, 0.12f, 6,
                              enabled ? theme->accent : Fade(theme->accent, 0.35f));
    int width = MeasureText(text, 12);
    DrawText(text, (int)(r.x + (r.width - width) / 2),
             (int)(r.y + (r.height - 12) / 2), 12,
             enabled ? theme->field : Fade(theme->field, 0.45f));
}

static bool moveChoiceButton(Rectangle r, const char *text, bool enabled)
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

    CheckerAction actions[MAX_CHECKER_ACTIONS];
    int action_count = game.phase == GAME_MOVE && selected_origin != -2
        ? getCheckerActions(selected_origin, actions, MAX_CHECKER_ACTIONS) : 0;
    for (int i = 0; i < action_count; ++i) {
        if (selected_action >= 0 && selected_action != i)
            continue;
        int destination = actions[i].moves[actions[i].count - 1].destination;
        if (destination >= 0) {
            int point = destination + 1;
            float cx = boardLayoutPointCenterX(board_layout, point);
            float cy = point >= 13 ? 265.0f : 455.0f;
            DrawCircleLines((int)cx, (int)cy, 20, theme->accent);
            DrawCircleLines((int)cx, (int)cy, 17, theme->field);
            char label[24];
            formatActionLabel(&actions[i], label, sizeof(label));
            int text_width = MeasureText(label, 10);
            DrawText(label, (int)cx - text_width / 2,
                     point >= 13 ? 278 : 432, 10, theme->accent);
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
    const char *turn_label;
    if (ai_state == AI_THINKING) turn_label = "AI THINKING";
    else if (ai_state == AI_MOVING)
        turn_label = TextFormat("AI MOVING %d OF %d", ai_move_index + 1, ai_plan.count);
    else if (ai_state == AI_ERROR) turn_label = "AI ERROR";
    else if (game.opening_roll) turn_label = "OPENING ROLL";
    else turn_label = game.side == PLAYER_WHITE ? "WHITE TO MOVE" : "BLACK TO MOVE";
    DrawText(turn_label, 1045, 64, 18, theme->accent);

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

    RulesTurnStatus turn_status = refreshLegalTurnCache();
    CheckerAction actions[MAX_CHECKER_ACTIONS];
    int action_count = game.phase == GAME_MOVE && selected_origin != -2
        ? getCheckerActions(selected_origin, actions, MAX_CHECKER_ACTIONS) : 0;
    if (selected_origin != -2) {
        DrawText("MOVE OPTIONS (steps / dice)", 1045, 239, 12, theme->accent);
        if (action_count == 0) {
            DrawText("No legal move from this checker.", 1045, 257, 11, theme->field);
        } else {
            const float gap = 4.0f;
            float width = (190.0f - gap * (action_count - 1)) / action_count;
            for (int i = 0; i < action_count; ++i) {
                char label[24];
                formatActionLabel(&actions[i], label, sizeof(label));
                Rectangle option = {
                    1045.0f + i * (width + gap), 253.0f, width, 31.0f
                };
                drawMoveChoice(option, label, isHumanTurn() && ai_state == AI_IDLE,
                               selected_action == i);
            }
        }
    } else {
        DrawText("Select a checker for move options.", 1045, 253, 11, theme->field);
    }

    bool all_dice_used = game.phase == GAME_MOVE && rulesAllDiceUsed(&game);
    bool can_control = isHumanTurn() && ai_state == AI_IDLE;
    drawButton((Rectangle){1045, 294, 190, 40}, "Roll",
               can_control && game.phase == GAME_ROLL &&
               (game_mode == MODE_LOCAL || !game.opening_roll));
    drawButton((Rectangle){1045, 340, 190, 40}, "Undo",
               can_control && undo_available && game.phase == GAME_MOVE);
    const char *turn_action = turn_status == RULES_TURNS_NO_MOVES
        ? "Pass Turn" : "Confirm Turn";
    bool can_finish_turn = turn_status == RULES_TURNS_NO_MOVES ||
        turn_status == RULES_TURNS_COMPLETE ||
        (turn_status == RULES_TURNS_READY && all_dice_used);
    drawButton((Rectangle){1045, 386, 190, 40}, turn_action,
               can_control && game.phase == GAME_MOVE && can_finish_turn);
    drawButton((Rectangle){1045, 432, 190, 40}, "Hint", can_control);
    drawButton((Rectangle){1045, 478, 190, 40}, "Bear Off",
               can_control && game.phase == GAME_MOVE && selected_origin >= 0);

    drawButton((Rectangle){1045, 524, 190, 40}, "Settings", true);
    drawButton((Rectangle){1045, 570, 190, 40}, "Menu", true);

    drawWrappedMessage(message, 1045, 632, 205, 12, theme->field);
    if (game.phase == GAME_MOVE &&
        turn_status != RULES_TURNS_READY &&
        turn_status != RULES_TURNS_NO_MOVES)
        DrawText("Legal-turn generation failed.", 1045, 614, 11, RED);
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
        const char *player_label;
        if (game_mode == MODE_HUMAN_VS_AI && side == (int)ai_side)
            player_label = "TAVLA AI";
        else if (game_mode == MODE_HUMAN_VS_AI)
            player_label = "HUMAN";
        else
            player_label = side == PLAYER_WHITE ? "PLAYER 1 - WHITE" : "PLAYER 2 - BLACK";
        DrawText(player_label, 28, y + 18, 15, theme->field);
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

static void finishTurn(bool passed)
{
    Player previous_side = game.side;
    game.side = game.side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
    game.phase = GAME_ROLL;
    game.dice_count = 0;
    game.turn_moves = 0;
    undo_available = false;
    setSelectedOrigin(-2);
    ai_state = AI_IDLE;
    ai_timer = 0.0f;
    ai_turn_count = 0;
    ai_move_index = 0;
    if (passed)
        snprintf(message, sizeof(message), "No legal moves. Turn passed.");
    else if (game_mode == MODE_HUMAN_VS_AI && previous_side == ai_side)
        snprintf(message, sizeof(message), "AI turn complete. Your turn.");
    else if (game_mode == MODE_HUMAN_VS_AI)
        snprintf(message, sizeof(message), "Your turn complete. AI is next.");
    else
        snprintf(message, sizeof(message), "Turn complete. Next player: %s.",
                 game.side == PLAYER_WHITE ? "White" : "Black");
}

static void handleGameInput(void)
{
    RulesTurnStatus turn_status = refreshLegalTurnCache();
    CheckerAction actions[MAX_CHECKER_ACTIONS];
    int action_count = game.phase == GAME_MOVE && selected_origin != -2
        ? getCheckerActions(selected_origin, actions, MAX_CHECKER_ACTIONS) : 0;

    if (button((Rectangle){1045,524,190,40}, "Settings", true)) {
        preview_theme = theme_id;
        screen = SCREEN_SETTINGS;
        return;
    }
    if (button((Rectangle){1045,570,190,40}, "Menu", true)) {
        screen = SCREEN_MENU;
        return;
    }

    if (!isHumanTurn() || ai_state != AI_IDLE)
        return;

    if (selected_origin != -2 && game.phase == GAME_MOVE) {
        const float gap = 4.0f;
        float width = action_count > 0
            ? (190.0f - gap * (action_count - 1)) / action_count : 0.0f;
        for (int i = 0; i < action_count; ++i) {
            Rectangle option = {
                1045.0f + i * (width + gap), 253.0f, width, 31.0f
            };
            if (moveChoiceButton(option, "", true)) {
                selected_action = i;
                char label[24];
                formatActionLabel(&actions[i], label, sizeof(label));
                snprintf(message, sizeof(message),
                         "Selected %s. Click its highlighted destination.", label);
                return;
            }
        }
    }

    if (button((Rectangle){1045,294,190,40}, "Roll", game.phase == GAME_ROLL))
        rollDice();
    if (button((Rectangle){1045,340,190,40}, "Undo",
               undo_available && game.phase == GAME_MOVE)) {
        gameRestore(&game, &undo_snapshot);
        undo_available = false;
        setSelectedOrigin(-2);
        snprintf(message, sizeof(message), "Move undone.");
    }
    bool all_dice_used = game.phase == GAME_MOVE && rulesAllDiceUsed(&game);
    bool forced_pass = turn_status == RULES_TURNS_NO_MOVES;
    const char *turn_button = forced_pass ? "Pass Turn" : "Confirm Turn";
    if (button((Rectangle){1045,386,190,40}, turn_button,
               game.phase == GAME_MOVE &&
               (forced_pass || turn_status == RULES_TURNS_COMPLETE ||
                (turn_status == RULES_TURNS_READY && all_dice_used)))) {
        finishTurn(forced_pass);
        return;
    }
    if (button((Rectangle){1045,432,190,40}, "Hint", true)) {
        if (game.phase != GAME_MOVE) {
            snprintf(message, sizeof(message), "Roll first to get a move hint.");
        } else if (turn_status == RULES_TURNS_NO_MOVES) {
            snprintf(message, sizeof(message), "No legal moves; confirm to pass.");
        } else if (turn_status == RULES_TURNS_COMPLETE) {
            snprintf(message, sizeof(message), "No dice remain. Confirm the turn.");
        } else if (turn_status != RULES_TURNS_READY) {
            snprintf(message, sizeof(message), "Hint unavailable: legal-turn generation failed.");
        } else {
            ComputerScore hint_score;
            Turn hint;
            ComputerChoiceStatus hint_status = turn_status == RULES_TURNS_READY
                ? computerChooseMediumTurn(&game, legal_turn_cache, legal_turn_count,
                                           &hint, &hint_score)
                : COMPUTER_CHOICE_INVALID_INPUT;
            if (hint_status == COMPUTER_CHOICE_OK) {
                setSelectedOrigin(hint.moves[0].origin);
                int from = hint.moves[0].origin >= 0
                    ? hint.moves[0].origin + 1 : 0;
                int to = hint.moves[0].destination >= 0
                    ? hint.moves[0].destination + 1 : 0;
                snprintf(message, sizeof(message),
                         "Suggested %d to %d with %d; heuristic score %d. Hint does not change the game.",
                         from, to, hint.moves[0].die, hint_score.total);
            } else {
                snprintf(message, sizeof(message), "Hint unavailable: no complete legal turn could be analyzed.");
            }
        }
    }
    if (button((Rectangle){1045,478,190,40}, "Bear Off",
               game.phase == GAME_MOVE && selected_origin >= 0)) {
        int bear_off_action = -1;
        int bear_off_count = 0;
        for (int i = 0; i < action_count; ++i) {
            if (actions[i].moves[actions[i].count - 1].destination == -1 &&
                (selected_action < 0 || selected_action == i)) {
                bear_off_action = i;
                ++bear_off_count;
            }
        }
        if (bear_off_count == 1) {
            applyCheckerAction(&actions[bear_off_action]);
        } else if (bear_off_count > 1) {
            snprintf(message, sizeof(message), "Select a die option before bearing off.");
        } else {
            snprintf(message, sizeof(message), "No legal bearing-off move from that checker.");
        }
    }
    if (game.phase != GAME_MOVE) return;
    if (click_available) {
        click_available = false;
        Vector2 mouse = getLogicalMouse();
        BoardHit hit = boardLayoutHitTest(board_layout, mouse.x, mouse.y);
        if (hit.kind == BOARD_HIT_NONE) {
            setSelectedOrigin(-2);
            return;
        }
        if (selected_origin == -2) {
            int sign = game.side == PLAYER_WHITE ? 1 : -1;
            int point = hit.kind == BOARD_HIT_POINT
                ? boardLayoutPointIndex(hit.point_number) : -1;
            if (hit.kind == BOARD_HIT_BAR && game.bar[game.side] > 0) {
                setSelectedOrigin(-1);
                snprintf(message, sizeof(message),
                         "Checker selected from the bar. Choose a move option, then a destination.");
                return;
            }
            if (point < 0 || game.board[point] * sign <= 0) {
                snprintf(message, sizeof(message), "Select one of your checkers.");
                return;
            }
            setSelectedOrigin(point);
            snprintf(message, sizeof(message),
                     "Choose a move option, then click its highlighted destination.");
        } else {
            int clicked_destination = hit.kind == BOARD_HIT_POINT
                ? boardLayoutPointIndex(hit.point_number) : -2;
            int matching_action = -1;
            int match_count = 0;
            for (int i = 0; i < action_count; ++i) {
                if (selected_action >= 0 && selected_action != i)
                    continue;
                if (actions[i].moves[actions[i].count - 1].destination ==
                    clicked_destination) {
                    matching_action = i;
                    ++match_count;
                }
            }
            if (match_count == 1) {
                applyCheckerAction(&actions[matching_action]);
            } else if (match_count > 1) {
                snprintf(message, sizeof(message),
                         "Several dice choices reach there. Select the move option first.");
            } else if (hit.kind == BOARD_HIT_POINT) {
                int point = boardLayoutPointIndex(hit.point_number);
                int sign = game.side == PLAYER_WHITE ? 1 : -1;
                if (point >= 0 && game.board[point] * sign > 0) {
                    setSelectedOrigin(point);
                    snprintf(message, sizeof(message),
                             "Source changed. Choose a move option and destination.");
                } else {
                    setSelectedOrigin(-2);
                    snprintf(message, sizeof(message), "That destination is not legal; selection cleared.");
                }
            } else {
                setSelectedOrigin(-2);
                snprintf(message, sizeof(message), "That is not a legal destination.");
            }
        }
    }
}

static void computerUpdate(float delta)
{
    if (screen != SCREEN_GAME || game_mode != MODE_HUMAN_VS_AI ||
        game.phase == GAME_OVER || ai_state == AI_ERROR)
        return;

    if (game.opening_roll && game.phase == GAME_ROLL) {
        if (ai_timer > 0.0f) {
            ai_timer -= delta;
            return;
        }
        rollDice();
        if (game.opening_roll) {
            ai_timer = 0.65f;
            return;
        }
        if (isComputerTurn()) {
            ai_state = AI_THINKING;
            ai_timer = 0.35f;
            snprintf(message, sizeof(message), "Opening roll won. Tavla AI is thinking.");
        } else {
            snprintf(message, sizeof(message), "You won the opening roll. Use both dice.");
        }
        return;
    }

    if (!isComputerTurn())
        return;

    if (ai_state == AI_IDLE) {
        if (game.phase == GAME_ROLL) {
            if (ai_timer > 0.0f) {
                ai_timer -= delta;
                return;
            }
            rollDice();
            ai_state = AI_THINKING;
            ai_timer = 0.35f;
            snprintf(message, sizeof(message), "Tavla AI rolled. Considering legal turns.");
            return;
        }
        if (game.phase == GAME_MOVE) {
            ai_state = AI_THINKING;
            ai_timer = 0.35f;
            snprintf(message, sizeof(message), "Tavla AI is considering complete legal turns.");
        }
        return;
    }

    if (ai_state == AI_THINKING) {
        ai_timer -= delta;
        if (ai_timer > 0.0f)
            return;

        RulesTurnStatus generated = refreshLegalTurnCache();
        ai_turn_count = legal_turn_count;
        if (generated == RULES_TURNS_NO_MOVES) {
            finishTurn(true);
            return;
        }
        if (generated != RULES_TURNS_READY) {
            ai_state = AI_ERROR;
            snprintf(message, sizeof(message),
                     "AI could not generate a complete turn (status %d). No pass was applied.",
                     (int)generated);
            return;
        }

        ComputerChoiceStatus choice;
        if (difficulty == AI_EASY) {
            choice = computerChooseEasyTurn(legal_turn_cache, ai_turn_count,
                                             aiRandom, &ai_random_state, &ai_plan);
            ai_has_score = false;
        } else if (difficulty == AI_MEDIUM) {
            choice = computerChooseMediumTurn(&game, legal_turn_cache, ai_turn_count,
                                              &ai_plan, &ai_score);
            ai_has_score = choice == COMPUTER_CHOICE_OK;
        } else {
            choice = computerChooseHardTurn(&game, legal_turn_cache, ai_turn_count,
                                            &ai_plan, &ai_score);
            ai_has_score = choice == COMPUTER_CHOICE_OK;
        }
        if (choice != COMPUTER_CHOICE_OK || ai_plan.count < 1 ||
            ai_plan.count > RULES_MAX_TURN_MOVES) {
            ai_state = AI_ERROR;
            snprintf(message, sizeof(message),
                     "AI decision failed validation (status %d).",
                     (int)choice);
            return;
        }

        ai_move_index = 0;
        ai_timer = 0.0f;
        ai_state = AI_MOVING;
        setSelectedOrigin(ai_plan.moves[0].origin);
        char first_move[48];
        formatMoveDescription(&ai_plan.moves[0], first_move, sizeof(first_move));
        snprintf(message, sizeof(message),
                 "AI selected a full turn. First: %s. Moving step 1 of %d.",
                 first_move, ai_plan.count);
        return;
    }

    if (ai_state == AI_MOVING) {
        ai_timer += delta;
        if (ai_timer < AI_MOVE_DELAY_SECONDS)
            return;
        ai_timer = 0.0f;

        if (ai_move_index < 0 || ai_move_index >= ai_plan.count) {
            ai_state = AI_ERROR;
            snprintf(message, sizeof(message), "AI move sequence ended unexpectedly.");
            return;
        }
        Move move = ai_plan.moves[ai_move_index];
        char moved_description[48];
        formatMoveDescription(&move, moved_description, sizeof(moved_description));
        if (!rulesApplyMove(&game, &move)) {
            ai_state = AI_ERROR;
            snprintf(message, sizeof(message),
                     "AI move failed rule validation. The turn was not silently passed.");
            return;
        }
        ++ai_move_index;
        undo_available = false;
        if (game.phase == GAME_OVER) {
            ai_state = AI_IDLE;
            screen = SCREEN_RESULTS;
            game_started = false;
            snprintf(message, sizeof(message), "Tavla AI wins!");
            return;
        }

        if (ai_move_index == ai_plan.count) {
            int score = ai_has_score ? ai_score.total : 0;
            int pip = ai_has_score ? ai_score.pips_advanced : 0;
            int point = ai_has_score ? ai_score.new_protected_points : 0;
            int pair = ai_has_score ? ai_score.new_adjacent_pairs : 0;
            int blot = ai_has_score ? ai_score.new_blots : 0;
            int hits = ai_has_score ? ai_score.hits : 0;
            finishTurn(false);
            if (difficulty == AI_EASY) {
                snprintf(message, sizeof(message),
                         "AI finished: %s. Easy selected a random legal turn.",
                         moved_description);
            } else if (difficulty == AI_MEDIUM) {
                snprintf(message, sizeof(message),
                         "AI finished: %s. Score %d: pips %+d, points +%d, pairs +%d, blots %d, hits +%d.",
                         moved_description, score, pip, point, pair, blot, hits);
            } else {
                snprintf(message, sizeof(message),
                         "AI finished: %s. Hard: expected hits %d/100 rolls, penalty %d, score %d.",
                         moved_description,
                         ai_score.expected_blots_hit_per_100_rolls,
                         ai_score.risk_penalty, ai_score.hard_total);
            }
        } else {
            setSelectedOrigin(ai_plan.moves[ai_move_index].origin);
            char next_move[48];
            formatMoveDescription(&ai_plan.moves[ai_move_index],
                                  next_move, sizeof(next_move));
            snprintf(message, sizeof(message),
                     "AI moved %s. Next: %s.",
                     moved_description, next_move);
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
        setup_mode = MODE_LOCAL;
        setup_human_side = PLAYER_WHITE;
        setup_difficulty = AI_MEDIUM;
        screen = SCREEN_SETUP;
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

static void drawSetup(void)
{
    const Theme *theme = themesGet(theme_id);
    DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, theme->background);
    DrawText("New Game", 60, 36, 34, theme->field);
    DrawText("Choose who plays and review the AI difficulty.",
             60, 82, 19, theme->accent);

    DrawText("Game mode", 80, 146, 20, theme->field);
    Rectangle local = {80, 182, 260, 56};
    Rectangle versus_ai = {360, 182, 300, 56};
    drawButton(local, "Human vs Human", true);
    drawButton(versus_ai, "Human vs Computer", true);
    DrawRectangleLinesEx(setup_mode == MODE_LOCAL ? local : versus_ai, 3, theme->accent);
    if (button(local, "Human vs Human", true)) setup_mode = MODE_LOCAL;
    if (button(versus_ai, "Human vs Computer", true)) setup_mode = MODE_HUMAN_VS_AI;

    if (setup_mode == MODE_HUMAN_VS_AI) {
        DrawText("Human plays as", 80, 276, 20, theme->field);
        Rectangle white = {80, 312, 190, 52};
        Rectangle black = {290, 312, 190, 52};
        drawButton(white, "White", true);
        drawButton(black, "Black", true);
        DrawRectangleLinesEx(setup_human_side == PLAYER_WHITE ? white : black,
                             3, theme->accent);
        if (button(white, "White", true)) setup_human_side = PLAYER_WHITE;
        if (button(black, "Black", true)) setup_human_side = PLAYER_BLACK;

        DrawText("Difficulty", 80, 392, 20, theme->field);
        Rectangle easy = {80, 428, 160, 52};
        Rectangle medium = {250, 428, 160, 52};
        Rectangle hard = {420, 428, 160, 52};
        drawButton(easy, "Easy", true);
        drawButton(medium, "Medium", true);
        drawButton(hard, "Hard", true);
        Rectangle selected_difficulty = setup_difficulty == AI_EASY ? easy :
            (setup_difficulty == AI_HARD ? hard : medium);
        DrawRectangleLinesEx(selected_difficulty, 3, theme->accent);
        if (button(easy, "Easy", true)) setup_difficulty = AI_EASY;
        if (button(medium, "Medium", true)) setup_difficulty = AI_MEDIUM;
        if (button(hard, "Hard", true)) setup_difficulty = AI_HARD;
        DrawText("Random legal turn", 80, 490, 14, theme->field);
        DrawText("Position heuristic", 250, 490, 14, theme->field);
        DrawText("Also estimates hit risk", 420, 490, 14, theme->field);
    } else {
        DrawText("Untimed local play. Opening roll decides who starts.",
                 80, 292, 19, theme->field);
    }

    DrawText(TextFormat("Appearance: %s", themesName(theme_id)),
             80, 548, 18, theme->field);
    Rectangle back = {80, 620, 180, 48};
    Rectangle start = {1000, 620, 220, 48};
    drawButton(back, "Back", true);
    drawButton(start, "Start Game", true);

    if (button(back, "Back", true)) {
        screen = SCREEN_MENU;
        return;
    }
    if (button(start, "Start Game", true)) {
        game_mode = setup_mode;
        difficulty = setup_difficulty;
        human_side = setup_human_side;
        ai_side = human_side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
        gameReset(&game);
        undo_available = false;
        setSelectedOrigin(-2);
        ai_state = AI_IDLE;
        ai_timer = 0.4f;
        ai_turn_count = 0;
        ai_move_index = 0;
        ai_has_score = false;
        game_started = true;
        snprintf(message, sizeof(message), "Opening roll: each side rolls one die.");
        screen = SCREEN_GAME;
    }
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

static void updateAndDrawFrame(void)
{
    mouse_position = GetMousePosition();
    click_available = IsMouseButtonPressed(MOUSE_LEFT_BUTTON);
    if (IsKeyPressed(KEY_F3))
        debug_overlay = !debug_overlay;
#ifdef __EMSCRIPTEN__
    if (!web_paused && screen == SCREEN_GAME && IsKeyPressed(KEY_ESCAPE))
#else
    if (screen == SCREEN_GAME && IsKeyPressed(KEY_ESCAPE))
#endif
        setSelectedOrigin(-2);
#ifdef __EMSCRIPTEN__
    if (!web_paused && screen == SCREEN_GAME)
#else
    if (screen == SCREEN_GAME)
#endif
        handleGameInput();
#ifdef __EMSCRIPTEN__
    if (!web_paused)
#endif
        computerUpdate(GetFrameTime());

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
    } else if (screen == SCREEN_SETUP) {
        drawSetup();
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
            ai_state = AI_IDLE;
            ai_timer = 0.4f;
            ai_has_score = false;
            screen = SCREEN_GAME;
            snprintf(message, sizeof(message), "Opening roll.");
        }
        if (button((Rectangle){660,390,190,52}, "Main Menu", true))
            screen = SCREEN_MENU;
    }
#ifdef __EMSCRIPTEN__
    if (web_paused) {
        const Theme *theme = themesGet(theme_id);
        DrawRectangle(0, 0, SCREEN_WIDTH, SCREEN_HEIGHT, Fade(BLACK, 0.56f));
        DrawText("PAUSED", 535, 320, 38, theme->field);
    }
#endif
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

#ifndef __EMSCRIPTEN__
static void cleanupApp(void)
{
    UnloadRenderTexture(logical_canvas);
    CloseWindow();
}
#endif

int main(void)
{
#ifndef __EMSCRIPTEN__
    SetConfigFlags(FLAG_WINDOW_RESIZABLE);
#endif
    InitWindow(SCREEN_WIDTH, SCREEN_HEIGHT, "Tavla Studio");
#ifndef __EMSCRIPTEN__
    SetWindowMinSize(960, 540);
#endif
    SetTargetFPS(60);
    SetRandomSeed((unsigned)GetTime());
    ai_random_state = (uint32_t)(GetTime() * 1000000.0) ^ UINT32_C(0xa511e9b3);
    if (ai_random_state == 0) ai_random_state = UINT32_C(0x9e3779b9);
    board_layout = boardLayoutDefault();
    logical_canvas = LoadRenderTexture(SCREEN_WIDTH, SCREEN_HEIGHT);
    SetTextureFilter(logical_canvas.texture, TEXTURE_FILTER_BILINEAR);
    theme_id = loadThemePreference();
    applied_theme = theme_id;
    preview_theme = theme_id;
    welcome_start = GetTime();
    gameReset(&game);

#ifdef __EMSCRIPTEN__
    emscripten_set_main_loop(updateAndDrawFrame, 0, 1);
#else
    while (!WindowShouldClose()) {
        updateAndDrawFrame();
    }
    cleanupApp();
#endif
    return 0;
}

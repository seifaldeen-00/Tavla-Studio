#include "board_layout.h"
#include "game.h"
#include "rules.h"
#include <stdio.h>
#include <string.h>

static int failures;
static int checks;

#define CHECK(condition, name) do { \
    ++checks; \
    if (!(condition)) { printf("[FAIL] %s\n", name); ++failures; } \
    else printf("[PASS] %s\n", name); \
} while (0)

static void clearGame(GameState *game)
{
    memset(game, 0, sizeof(*game));
    game->phase = GAME_MOVE;
    game->side = PLAYER_WHITE;
}

static bool hasMove(const Move *moves, int count, int origin, int destination, int die)
{
    for (int i = 0; i < count; ++i)
        if (moves[i].origin == origin && moves[i].destination == destination &&
            moves[i].die == die)
            return true;
    return false;
}

static void testBoardLayout(void)
{
    BoardLayout layout = boardLayoutDefault();
    int total_points = 0;
    for (int point = 1; point <= 24; ++point) {
        float x = boardLayoutPointCenterX(layout, point);
        float y = point >= 13 ? 180.0f : 540.0f;
        BoardHit hit = boardLayoutHitTest(layout, x, y);
        CHECK(hit.kind == BOARD_HIT_POINT && hit.point_number == point,
              "each point center resolves to its own printed point");
        CHECK(boardLayoutPointIndex(point) == point - 1,
              "printed point converts to checked array index");
        ++total_points;
    }
    CHECK(total_points == 24, "all 24 point centers tested");

    BoardHit bar = boardLayoutHitTest(layout, 620.0f, 200.0f);
    CHECK(bar.kind == BOARD_HIT_BAR, "central bar excluded from point hit targets");
    BoardHit gap = boardLayoutHitTest(layout, 500.0f, 360.0f);
    CHECK(gap.kind == BOARD_HIT_NONE, "center gap is not a point");
    BoardHit outside = boardLayoutHitTest(layout, 100.0f, 200.0f);
    CHECK(outside.kind == BOARD_HIT_NONE, "outside board is not a point");
    CHECK(boardLayoutPointIndex(0) == -1 && boardLayoutPointIndex(25) == -1,
          "out-of-range printed points rejected");
    BoardHit old_test_source = boardLayoutHitTest(layout, 481.0f, 660.0f);
    BoardHit old_test_target = boardLayoutHitTest(layout, 759.0f, 660.0f);
    CHECK(old_test_source.kind == BOARD_HIT_POINT && old_test_source.point_number == 8,
          "reported 3-1 source coordinate selects point 8");
    CHECK(old_test_target.kind == BOARD_HIT_POINT && old_test_target.point_number == 5,
          "reported 3-1 destination coordinate selects point 5");

    const int widths[] = {1280, 1600, 1920, 1600};
    const int heights[] = {720, 900, 1080, 1000};
    for (int size = 0; size < 4; ++size) {
        for (int point = 1; point <= 24; ++point) {
            float vx = boardLayoutPointCenterX(layout, point);
            float vy = point >= 13 ? 180.0f : 540.0f;
            float scale_x = (float)widths[size] / 1280.0f;
            float scale_y = (float)heights[size] / 720.0f;
            float scale = scale_x < scale_y ? scale_x : scale_y;
            float sx = ((float)widths[size] - 1280.0f * scale) / 2.0f + vx * scale;
            float sy = ((float)heights[size] - 720.0f * scale) / 2.0f + vy * scale;
            float mapped_x;
            float mapped_y;
            boardLayoutScreenToVirtual(widths[size], heights[size], sx, sy,
                                       &mapped_x, &mapped_y);
            BoardHit hit = boardLayoutHitTest(layout, mapped_x, mapped_y);
            CHECK(hit.kind == BOARD_HIT_POINT && hit.point_number == point,
                  "scaled window point maps back to same point");
        }
    }
}

static void testOpeningAndTurns(void)
{
    GameState game;
    gameReset(&game);
    CHECK(game.board[23] == 2, "opening: 2 white on 24");
    CHECK(game.board[12] == 5, "opening: 5 white on 13");
    CHECK(game.board[7] == 3, "opening: 3 white on 8");
    CHECK(game.board[5] == 5, "opening: 5 white on 6");
    CHECK(gameValidate(&game), "opening: 15 checker invariant");
    CHECK(gameCalculatePips(&game, PLAYER_WHITE) == 167, "opening: White 167 pips");
    CHECK(gameCalculatePips(&game, PLAYER_BLACK) == 167, "opening: Black 167 pips");

    game.opening_roll = false;
    game.phase = GAME_MOVE;
    game.dice_count = 2;
    game.dice[0] = 3;
    game.dice[1] = 1;
    Move moves[96];
    int count = rulesGenerateMoves(&game, moves, 96);
    CHECK(hasMove(moves, count, 7, 4, 3), "3-1 legal-turn generator offers 8 to 5");
    CHECK(hasMove(moves, count, 5, 4, 1), "3-1 legal-turn generator offers 6 to 5");

    Move first = {7, 4, 3, 0, false};
    CHECK(rulesIsValidMove(&game, &first), "ordinary 8 to 5 move validates");
    GameSnapshot before;
    gameSnapshot(&game, &before);
    CHECK(rulesApplyMove(&game, &first), "ordinary move applies");
    CHECK(gameCalculatePips(&game, PLAYER_WHITE) == 164, "White pips fall 167 to 164");
    CHECK(gameValidate(&game), "invariant preserved after move");
    gameRestore(&game, &before);
    CHECK(gameCalculatePips(&game, PLAYER_WHITE) == 167, "snapshot undo restores pips");
    CHECK(game.die_used[0] == false, "snapshot undo restores unused die");

    clearGame(&game);
    game.borne_off[PLAYER_WHITE] = 14;
    game.borne_off[PLAYER_BLACK] = 15;
    game.board[10] = 1;
    game.board[6] = -2;
    game.borne_off[PLAYER_BLACK] -= 2;
    game.dice_count = 2;
    game.dice[0] = 1;
    game.dice[1] = 3;
    count = rulesGenerateMoves(&game, moves, 96);
    CHECK(count > 0, "higher-die test has a playable move");
    CHECK(hasMove(moves, count, 10, 7, 3), "when only one die can be used, higher die is required");
    CHECK(!hasMove(moves, count, 10, 9, 1), "lower die is excluded by higher-die rule");

    clearGame(&game);
    game.bar[PLAYER_WHITE] = 1;
    game.borne_off[PLAYER_WHITE] = 14;
    game.borne_off[PLAYER_BLACK] = 15;
    game.dice_count = 1;
    game.dice[0] = 6;
    Move enter = {-1, 18, 6, 0, false};
    CHECK(rulesIsValidMove(&game, &enter), "White enters on point 19 with a six");
    CHECK(rulesApplyMove(&game, &enter), "bar entry applies");
    CHECK(game.bar[PLAYER_WHITE] == 0 && game.board[18] == 1,
          "bar entry removes checker from bar and places it on point");
    CHECK(gameValidate(&game), "bar entry preserves checker invariant");

    clearGame(&game);
    game.bar[PLAYER_WHITE] = 15;
    game.borne_off[PLAYER_BLACK] = 11;
    game.board[23] = -2;
    game.board[21] = -2;
    game.dice_count = 2;
    game.dice[0] = 1;
    game.dice[1] = 3;
    CHECK(rulesGenerateMoves(&game, moves, 96) == 0,
          "fully blocked bar entries generate a forced pass");
}

static void testHitsAndBearingOff(void)
{
    GameState game;
    clearGame(&game);
    game.borne_off[PLAYER_WHITE] = 14;
    game.borne_off[PLAYER_BLACK] = 14;
    game.board[5] = 1;
    game.board[2] = -1;
    game.dice_count = 1;
    game.dice[0] = 3;
    Move hit = {5, 2, 3, 0, false};
    CHECK(rulesApplyMove(&game, &hit), "single opponent checker can be hit");
    CHECK(game.board[2] == 1 && game.bar[PLAYER_BLACK] == 1,
          "hit sends opponent checker to bar");
    CHECK(gameValidate(&game), "hit preserves checker invariant");

    clearGame(&game);
    game.board[4] = 5;
    game.board[1] = 10;
    game.borne_off[PLAYER_BLACK] = 15;
    game.dice_count = 1;
    game.dice[0] = 6;
    Move oversize = {4, -1, 6, 0, false};
    CHECK(rulesCanBearOff(&game, PLAYER_WHITE), "all White checkers are home");
    CHECK(rulesIsValidMove(&game, &oversize),
          "oversize die bears off farthest checker when none is farther");
    CHECK(rulesApplyMove(&game, &oversize), "oversize bearing-off move applies");
    CHECK(game.borne_off[PLAYER_WHITE] == 1 && gameValidate(&game),
          "bearing off updates tray and preserves invariant");

    clearGame(&game);
    game.board[4] = 1;
    game.board[1] = 1;
    game.board[0] = 1;
    game.board[6] = 1;
    game.board[7] = 1;
    game.board[8] = 1;
    game.board[9] = 1;
    game.board[10] = 1;
    game.board[11] = 1;
    game.board[12] = 1;
    game.board[13] = 1;
    game.board[14] = 1;
    game.board[15] = 1;
    game.board[16] = 1;
    game.board[17] = 1;
    game.dice_count = 1;
    game.dice[0] = 6;
    Move premature = {4, -1, 6, 0, false};
    CHECK(!rulesIsValidMove(&game, &premature),
          "cannot bear off while a checker remains outside home");
    Move out_of_bounds = {BOARD_POINTS, 0, 6, 0, false};
    CHECK(!rulesIsValidMove(&game, &out_of_bounds),
          "out-of-range source point is rejected");
}

static void testBlackAndDoubles(void)
{
    GameState game;
    clearGame(&game);
    game.side = PLAYER_BLACK;
    game.borne_off[PLAYER_BLACK] = 14;
    game.borne_off[PLAYER_WHITE] = 15;
    game.board[10] = -1;
    game.dice_count = 1;
    game.dice[0] = 2;
    Move black_move = {10, 12, 2, 0, false};
    CHECK(rulesIsValidMove(&game, &black_move),
          "Black moves toward increasing point numbers");
    CHECK(rulesApplyMove(&game, &black_move), "Black movement applies");
    CHECK(game.board[10] == 0 && game.board[12] == -1,
          "Black checker advances to expected point");

    clearGame(&game);
    game.borne_off[PLAYER_WHITE] = 14;
    game.borne_off[PLAYER_BLACK] = 15;
    game.board[10] = 1;
    game.dice_count = 4;
    for (int i = 0; i < 4; ++i) game.dice[i] = 2;
    for (int step = 0; step < 4; ++step) {
        Move moves[96];
        int count = rulesGenerateMoves(&game, moves, 96);
        CHECK(count > 0, "double has a legal continuation");
        if (count > 0)
            CHECK(rulesApplyMove(&game, &moves[0]), "double move applies");
    }
    CHECK(rulesAllDiceUsed(&game), "doubles provide four die uses");
    CHECK(game.board[2] == 1 && gameValidate(&game),
          "four double moves advance checker and preserve invariant");
    Move reused = {2, 0, 2, 0, false};
    CHECK(!rulesIsValidMove(&game, &reused), "consumed die cannot be reused");

    clearGame(&game);
    game.borne_off[PLAYER_WHITE] = 14;
    game.borne_off[PLAYER_BLACK] = 15;
    game.board[0] = 1;
    game.dice_count = 1;
    game.dice[0] = 1;
    Move final_checker = {0, -1, 1, 0, false};
    CHECK(rulesApplyMove(&game, &final_checker), "final checker can bear off");
    CHECK(gameIsWinner(&game, PLAYER_WHITE) && game.phase == GAME_OVER,
          "fifteenth checker ends game exactly once");
}

static void testOpeningRollCombinations(void)
{
    for (int first = 1; first <= 6; ++first) {
        for (int second = 1; second <= 6; ++second) {
            GameState game;
            gameReset(&game);
            game.opening_roll = false;
            game.phase = GAME_MOVE;
            game.dice_count = first == second ? 4 : 2;
            for (int i = 0; i < game.dice_count; ++i)
                game.dice[i] = first == second ? first : (i == 0 ? first : second);

            Move moves[96];
            int count = rulesGenerateMoves(&game, moves, 96);
            CHECK(count > 0, "each opening roll has a legal first move");
            for (int i = 0; i < count; ++i)
                CHECK(rulesIsValidMove(&game, &moves[i]),
                      "generated opening move passes independent validation");
        }
    }
}

int main(void)
{
    testBoardLayout();
    testOpeningAndTurns();
    testHitsAndBearingOff();
    testBlackAndDoubles();
    testOpeningRollCombinations();
    printf("\n%d checks, %d failure(s)\n", checks, failures);
    return failures == 0 ? 0 : 1;
}

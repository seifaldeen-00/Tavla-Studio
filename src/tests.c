#include "game.h"
#include "rules.h"
#include <stdio.h>

static int failures;

#define CHECK(condition, name) do { \
    if (!(condition)) { printf("[FAIL] %s\n", name); ++failures; } \
    else printf("[PASS] %s\n", name); \
} while (0)

int main(void)
{
    GameState game;
    gameReset(&game);
    CHECK(game.board[23] == 2, "opening: 2 white on 24");
    CHECK(game.board[12] == 5, "opening: 5 white on 13");
    CHECK(game.board[7] == 3, "opening: 3 white on 8");
    CHECK(game.board[5] == 5, "opening: 5 white on 6");
    CHECK(gameValidate(&game), "opening: invariant 15 per side");
    CHECK(gameCalculatePips(&game, PLAYER_WHITE) == 167, "opening: White 167 pip count");
    CHECK(gameCalculatePips(&game, PLAYER_BLACK) == 167, "opening: Black 167 pip count");

    game.dice_count = 2;
    game.dice[0] = 3;
    game.dice[1] = 1;
    game.die_used[0] = false;
    game.die_used[1] = false;
    Move move = {7, 4, 3, 0, false};
    CHECK(rulesIsValidMove(&game, &move), "opening 3: move 8 to 5");
    move.origin = 5;
    move.destination = 4;
    move.die = 1;
    move.die_index = 1;
    CHECK(rulesIsValidMove(&game, &move), "opening 1: move 6 to 5");

    GameState bar;
    gameReset(&bar);
    bar.board[23] = 1;
    bar.board[18] = 0;
    bar.bar[PLAYER_WHITE] = 1;
    bar.dice_count = 2;
    bar.dice[0] = 6;
    bar.dice[1] = 1;
    Move enter = {-1, 18, 6, 0, false};
    CHECK(rulesIsValidMove(&bar, &enter), "bar entry: 6 enters white on 19");

    GameState bearing;
    gameReset(&bearing);
    for (int i = 0; i < BOARD_POINTS; ++i) bearing.board[i] = 0;
    bearing.board[4] = 5;
    bearing.board[1] = 10;
    bearing.borne_off[0] = 0;
    bearing.dice_count = 1;
    bearing.dice[0] = 6;
    bearing.die_used[0] = false;
    Move exact = {4, -1, 6, 0, false};
    CHECK(rulesCanBearOff(&bearing, PLAYER_WHITE), "bearing off: all pieces in home");
    CHECK(rulesIsValidMove(&bearing, &exact), "bearing off: oversized roll removes farthest checker");

    printf("\n%d failure(s)\n", failures);
    return failures == 0 ? 0 : 1;
}

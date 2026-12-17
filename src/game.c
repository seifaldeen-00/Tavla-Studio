#include "game.h"
#include <string.h>

void gameReset(GameState *game)
{
    memset(game, 0, sizeof(*game));
    game->board[23] = 2;
    game->board[12] = 5;
    game->board[7] = 3;
    game->board[5] = 5;
    game->board[0] = -2;
    game->board[11] = -5;
    game->board[16] = -3;
    game->board[18] = -5;
    game->side = PLAYER_WHITE;
    game->phase = GAME_ROLL;
    game->opening_roll = true;
}

void gameSnapshot(const GameState *game, GameSnapshot *snapshot)
{
    memcpy(snapshot, game, sizeof(*snapshot));
}

void gameRestore(GameState *game, const GameSnapshot *snapshot)
{
    memcpy(game, snapshot, sizeof(*snapshot));
}

bool gameValidate(const GameState *game)
{
    if (!game || game->side < PLAYER_WHITE || game->side > PLAYER_BLACK)
        return false;
    for (int side = 0; side < 2; ++side) {
        if (game->bar[side] < 0 || game->bar[side] > CHECKERS_PER_PLAYER ||
            game->borne_off[side] < 0 || game->borne_off[side] > CHECKERS_PER_PLAYER)
            return false;
        int total = game->bar[side] + game->borne_off[side];
        for (int i = 0; i < BOARD_POINTS; ++i) {
            if (game->board[i] < -CHECKERS_PER_PLAYER ||
                game->board[i] > CHECKERS_PER_PLAYER)
                return false;
            if ((side == 0 && game->board[i] > 0) ||
                (side == 1 && game->board[i] < 0))
                total += (side == 0) ? game->board[i] : -game->board[i];
        }
        if (total != CHECKERS_PER_PLAYER)
            return false;
    }
    return true;
}

int gameCalculatePips(const GameState *game, Player player)
{
    if (!game || (player != PLAYER_WHITE && player != PLAYER_BLACK))
        return 0;
    int pip = 0;
    if (player == PLAYER_WHITE) {
        for (int i = 0; i < BOARD_POINTS; ++i)
            if (game->board[i] > 0) pip += (i + 1) * game->board[i];
        pip += game->bar[PLAYER_WHITE] * 25;
    } else {
        for (int i = 0; i < BOARD_POINTS; ++i)
            if (game->board[i] < 0) pip += (25 - (i + 1)) * (-game->board[i]);
        pip += game->bar[PLAYER_BLACK] * 25;
    }
    return pip;
}

bool gameIsWinner(const GameState *game, Player player)
{
    if (!game || (player != PLAYER_WHITE && player != PLAYER_BLACK))
        return false;
    return game->borne_off[player] == CHECKERS_PER_PLAYER;
}

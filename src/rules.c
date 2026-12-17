#include "rules.h"
#include <stddef.h>

static int sideSign(Player player) { return player == PLAYER_WHITE ? 1 : -1; }

bool rulesCanBearOff(const GameState *game, Player player)
{
    if (game->bar[player] != 0) return false;
    if (player == PLAYER_WHITE) {
        for (int i = 6; i < BOARD_POINTS; ++i)
            if (game->board[i] > 0) return false;
    } else {
        for (int i = 0; i < 18; ++i)
            if (game->board[i] < 0) return false;
    }
    return true;
}

bool rulesIsValidMove(const GameState *game, const Move *move)
{
    if (!game || !move || move->die_index < 0 || move->die_index >= game->dice_count)
        return false;
    if (game->die_used[move->die_index])
        return false;
    if (game->dice[move->die_index] != move->die)
        return false;
    if (move->die < 1 || move->die > 6)
        return false;
    if (game->bar[game->side] > 0 && move->origin != -1)
        return false;

    int sign = sideSign(game->side);
    int destination = move->destination;
    if (destination < -1 || destination >= BOARD_POINTS)
        return false;

    if (game->side == PLAYER_WHITE) {
        if (game->bar[game->side] > 0)
            destination = 24 - move->die;
        else if (destination == -1)
            destination = move->origin - move->die;
        else if (destination != move->origin - move->die)
            return false;
    } else {
        if (game->bar[game->side] > 0)
            destination = move->die - 1;
        else if (destination == -1)
            destination = move->origin + move->die;
        else if (destination != move->origin + move->die)
            return false;
    }

    if (destination >= 0 && destination < BOARD_POINTS) {
        int target = game->board[destination];
        if (target * sign < -1)
            return false;
    } else if (destination < 0 || destination >= BOARD_POINTS) {
        if (!rulesCanBearOff(game, game->side)) return false;
        if (game->side == PLAYER_WHITE) {
            int distance = move->origin + 1;
            if (move->die < distance) return false;
            if (move->die > distance) {
                for (int i = move->origin + 1; i < BOARD_POINTS; ++i)
                    if (game->board[i] > 0) return false;
            }
        } else {
            int distance = BOARD_POINTS - move->origin;
            if (move->die < distance) return false;
            if (move->die > distance) {
                for (int i = 0; i < move->origin; ++i)
                    if (game->board[i] < 0) return false;
            }
        }
    }

    if (move->origin >= 0) {
        if (game->board[move->origin] * sign <= 0)
            return false;
    }
    return true;
}

int rulesGenerateMoves(const GameState *game, Move *moves, int capacity)
{
    int count = 0;
    for (int die_index = 0; die_index < game->dice_count && count < capacity; ++die_index) {
        if (game->die_used[die_index]) continue;
        int die = game->dice[die_index];
        if (game->bar[game->side] > 0) {
            int dest = game->side == PLAYER_WHITE ? 24 - die : die - 1;
            Move move = {-1, dest, die, die_index, false};
            if (dest >= 0 && dest < BOARD_POINTS &&
                (game->board[dest] * (game->side == PLAYER_WHITE ? 1 : -1) >= -1) &&
                rulesIsValidMove(game, &move))
                moves[count++] = move;
        } else {
            for (int origin = 0; origin < BOARD_POINTS && count < capacity; ++origin) {
                int sign = game->side == PLAYER_WHITE ? 1 : -1;
                if (game->board[origin] * sign <= 0) continue;
                int dest = game->side == PLAYER_WHITE ? origin - die : origin + die;
                if (dest < 0 || dest >= BOARD_POINTS)
                    dest = -1;
                Move move = {origin, dest, die, die_index, false};
                if (rulesIsValidMove(game, &move))
                    moves[count++] = move;
            }
        }
    }
    return count;
}

bool rulesApplyMove(GameState *game, const Move *move)
{
    if (!rulesIsValidMove(game, move)) return false;
    int sign = sideSign(game->side);

    if (move->origin == -1) {
        game->bar[game->side]--;
    } else {
        game->board[move->origin] -= sign;
    }

    int destination = move->destination;
    if (game->side == PLAYER_WHITE && game->bar[game->side] >= 0 &&
        move->origin == -1)
        destination = 24 - move->die;
    else if (game->side == PLAYER_BLACK && move->origin == -1)
        destination = move->die - 1;

    if (game->side == PLAYER_WHITE && move->destination == -1)
        destination = -1;
    if (game->side == PLAYER_BLACK && move->destination == -1)
        destination = -1;

    if (destination < 0 || destination >= BOARD_POINTS) {
        game->borne_off[game->side]++;
    } else {
        if (game->board[destination] == -sign) {
            game->board[destination] = 0;
            game->bar[1 - game->side]++;
        }
        game->board[destination] += sign;
    }

    game->die_used[move->die_index] = true;
    game->turn_moves++;
    if (gameValidate(game)) game->phase = GAME_MOVE;
    return true;
}

bool rulesAllDiceUsed(const GameState *game)
{
    for (int i = 0; i < game->dice_count; ++i)
        if (!game->die_used[i]) return false;
    return true;
}

int rulesConsumeDie(GameState *game, int die)
{
    (void)game;
    (void)die;
    return 0;
}

#include "rules.h"

static int sideSign(Player player)
{
    return player == PLAYER_WHITE ? 1 : -1;
}

bool rulesCanBearOff(const GameState *game, Player player)
{
    if (!game || player < PLAYER_WHITE || player > PLAYER_BLACK ||
        game->bar[player] != 0)
        return false;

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
    if (!game || !move || game->side < PLAYER_WHITE || game->side > PLAYER_BLACK ||
        game->dice_count < 1 || game->dice_count > 4 ||
        move->die_index < 0 || move->die_index >= game->dice_count ||
        move->die < 1 || move->die > 6 ||
        game->die_used[move->die_index] ||
        game->dice[move->die_index] != move->die)
        return false;

    if (move->origin < -1 || move->origin >= BOARD_POINTS ||
        move->destination < -1 || move->destination >= BOARD_POINTS)
        return false;
    if ((move->origin == -1) != (game->bar[game->side] > 0))
        return false;

    const int sign = sideSign(game->side);
    if (move->origin >= 0 && game->board[move->origin] * sign <= 0)
        return false;

    int expected;
    if (move->origin == -1) {
        expected = game->side == PLAYER_WHITE ? 24 - move->die : move->die - 1;
    } else {
        expected = game->side == PLAYER_WHITE
            ? move->origin - move->die
            : move->origin + move->die;
        if (expected < 0 || expected >= BOARD_POINTS)
            expected = -1;
    }
    if (move->destination != expected)
        return false;

    if (expected == -1) {
        if (move->origin < 0 || !rulesCanBearOff(game, game->side))
            return false;
        int distance = game->side == PLAYER_WHITE
            ? move->origin + 1
            : BOARD_POINTS - move->origin;
        if (move->die < distance)
            return false;
        if (move->die > distance) {
            if (game->side == PLAYER_WHITE) {
                for (int i = move->origin + 1; i < BOARD_POINTS; ++i)
                    if (game->board[i] > 0) return false;
            } else {
                for (int i = 0; i < move->origin; ++i)
                    if (game->board[i] < 0) return false;
            }
        }
        return true;
    }

    return game->board[expected] * sign >= -1;
}

static int generateCandidates(const GameState *game, Move *moves, int capacity)
{
    int count = 0;
    const int sign = sideSign(game->side);
    for (int die_index = 0; die_index < game->dice_count; ++die_index) {
        if (game->die_used[die_index]) continue;
        int die = game->dice[die_index];
        bool interchangeable_die = false;
        for (int earlier = 0; earlier < die_index; ++earlier) {
            if (!game->die_used[earlier] && game->dice[earlier] == die) {
                interchangeable_die = true;
                break;
            }
        }
        if (interchangeable_die) continue;
        if (game->bar[game->side] > 0) {
            int destination = game->side == PLAYER_WHITE ? 24 - die : die - 1;
            Move move = {-1, destination, die, die_index, false};
            if (rulesIsValidMove(game, &move)) {
                if (count < capacity) moves[count] = move;
                ++count;
            }
            continue;
        }
        for (int origin = 0; origin < BOARD_POINTS; ++origin) {
            if (game->board[origin] * sign <= 0) continue;
            int destination = game->side == PLAYER_WHITE ? origin - die : origin + die;
            if (destination < 0 || destination >= BOARD_POINTS)
                destination = -1;
            Move move = {origin, destination, die, die_index, false};
            if (rulesIsValidMove(game, &move)) {
                if (count < capacity) moves[count] = move;
                ++count;
            }
        }
    }
    return count < capacity ? count : capacity;
}

bool rulesApplyMove(GameState *game, const Move *move)
{
    if (!gameValidate(game) || !rulesIsValidMove(game, move))
        return false;

    const Player side = game->side;
    const int sign = sideSign(side);
    if (move->origin == -1)
        --game->bar[side];
    else
        game->board[move->origin] -= sign;

    if (move->destination == -1) {
        ++game->borne_off[side];
    } else {
        if (game->board[move->destination] == -sign) {
            game->board[move->destination] = 0;
            ++game->bar[1 - side];
        }
        game->board[move->destination] += sign;
    }

    game->die_used[move->die_index] = true;
    ++game->turn_moves;
    if (gameIsWinner(game, side))
        game->phase = GAME_OVER;
    return gameValidate(game);
}

static int bestRemainingMoves(const GameState *game)
{
    if (game->phase == GAME_OVER)
        return 0;
    Move candidates[96];
    int count = generateCandidates(game, candidates, 96);
    int best = 0;
    for (int i = 0; i < count; ++i) {
        GameState next = *game;
        if (!rulesApplyMove(&next, &candidates[i]))
            continue;
        int length = 1 + bestRemainingMoves(&next);
        if (length > best) best = length;
    }
    return best;
}

static bool higherDieRequired(const GameState *game, const Move *candidates,
                              int candidate_count, int best)
{
    int remaining_count = 0;
    int first_die = 0;
    int second_die = 0;
    for (int i = 0; i < game->dice_count; ++i) {
        if (game->die_used[i]) continue;
        if (remaining_count == 0) first_die = game->dice[i];
        else if (remaining_count == 1) second_die = game->dice[i];
        ++remaining_count;
    }
    if (best != 1 || remaining_count != 2 || first_die == second_die)
        return false;

    int high = first_die > second_die ? first_die : second_die;
    bool high_playable = false;
    bool low_playable = false;
    for (int i = 0; i < candidate_count; ++i) {
        if (candidates[i].die == high) high_playable = true;
        else low_playable = true;
    }
    return high_playable && low_playable;
}

int rulesGenerateMoves(const GameState *game, Move *moves, int capacity)
{
    if (!game || !moves || capacity <= 0 || game->phase != GAME_MOVE)
        return 0;

    Move candidates[96];
    int count = generateCandidates(game, candidates, 96);
    if (count == 0) return 0;

    int best = bestRemainingMoves(game);
    bool enforce_higher_die = higherDieRequired(game, candidates, count, best);
    int high_die = 0;
    if (enforce_higher_die) {
        for (int i = 0; i < game->dice_count; ++i) {
            if (game->die_used[i]) continue;
            if (game->dice[i] > high_die) high_die = game->dice[i];
        }
    }

    int result = 0;
    for (int i = 0; i < count; ++i) {
        if (enforce_higher_die && candidates[i].die != high_die)
            continue;

        GameState next = *game;
        if (!rulesApplyMove(&next, &candidates[i]))
            continue;
        if (1 + bestRemainingMoves(&next) != best)
            continue;

        bool duplicate = false;
        for (int j = 0; j < result; ++j) {
            if (moves[j].origin == candidates[i].origin &&
                moves[j].destination == candidates[i].destination &&
                moves[j].die == candidates[i].die)
                duplicate = true;
        }
        if (!duplicate && result < capacity)
            moves[result++] = candidates[i];
    }
    return result;
}

typedef struct {
    Turn *turns;
    size_t capacity;
    size_t count;
    int target_uses;
    bool overflow;
} TurnCollector;

static void collectMaximumTurns(const GameState *game, Turn *path,
                                TurnCollector *collector)
{
    if (collector->overflow)
        return;
    if (path->count == collector->target_uses) {
        if (collector->count == collector->capacity) {
            collector->overflow = true;
            return;
        }
        collector->turns[collector->count++] = *path;
        return;
    }
    if (game->phase == GAME_OVER)
        return;

    int remaining_best = bestRemainingMoves(game);
    Move candidates[96];
    int candidate_count = generateCandidates(game, candidates, 96);
    bool enforce_higher = path->count == 0 &&
        higherDieRequired(game, candidates, candidate_count, remaining_best);
    int high_die = 0;
    if (enforce_higher) {
        for (int i = 0; i < game->dice_count; ++i) {
            if (!game->die_used[i] && game->dice[i] > high_die)
                high_die = game->dice[i];
        }
    }

    for (int i = 0; i < candidate_count && !collector->overflow; ++i) {
        if (enforce_higher && candidates[i].die != high_die)
            continue;

        GameState next = *game;
        if (!rulesApplyMove(&next, &candidates[i]))
            continue;
        if (1 + bestRemainingMoves(&next) != remaining_best)
            continue;

        path->moves[path->count++] = candidates[i];
        collectMaximumTurns(&next, path, collector);
        --path->count;
    }
}

RulesTurnStatus rulesGenerateTurns(const GameState *game, Turn *turns,
                                   size_t capacity, size_t *turn_count)
{
    if (turn_count) *turn_count = 0;
    if (!game || !turns || capacity == 0 || !turn_count ||
        !gameValidate(game) || game->phase != GAME_MOVE ||
        game->dice_count < 1 || game->dice_count > 4)
        return RULES_TURNS_INVALID_INPUT;
    if (rulesAllDiceUsed(game))
        return RULES_TURNS_COMPLETE;

    int maximum_uses = bestRemainingMoves(game);
    if (maximum_uses == 0)
        return RULES_TURNS_NO_MOVES;

    Turn path = {0};
    TurnCollector collector = {turns, capacity, 0, maximum_uses, false};
    collectMaximumTurns(game, &path, &collector);
    if (collector.overflow)
        return RULES_TURNS_CAPACITY_EXCEEDED;

    *turn_count = collector.count;
    return collector.count > 0 ? RULES_TURNS_READY : RULES_TURNS_NO_MOVES;
}

bool rulesAllDiceUsed(const GameState *game)
{
    if (!game) return true;
    for (int i = 0; i < game->dice_count; ++i)
        if (!game->die_used[i]) return false;
    return true;
}

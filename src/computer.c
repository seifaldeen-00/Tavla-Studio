#include "computer.h"

#define SCORE_BEAR_OFF 20
#define SCORE_HIT 15
#define SCORE_NEW_POINT 10
#define SCORE_NEW_PAIR 8
#define SCORE_PIP 1
#define SCORE_NEW_BLOT (-8)
#define SCORE_BROKEN_HOME (-6)
#define HARD_HIT_RISK_WEIGHT 25

static int checkerCountAt(const GameState *game, Player side, int point)
{
    int value = game->board[point];
    if (side == PLAYER_WHITE)
        return value > 0 ? value : 0;
    return value < 0 ? -value : 0;
}

static int countBlots(const GameState *game, Player side)
{
    int blots = 0;
    for (int point = 0; point < BOARD_POINTS; ++point)
        if (checkerCountAt(game, side, point) == 1) ++blots;
    return blots;
}

static bool isHomePoint(Player side, int point)
{
    return side == PLAYER_WHITE ? point < 6 : point >= 18;
}

static int opponentEntryPoint(Player side, int die)
{
    return side == PLAYER_WHITE ? 24 - die : die - 1;
}

static bool opponentCanHitBlot(const GameState *position, Player side,
                               int target, int die_one, int die_two)
{
    Player opponent = side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
    int direction = opponent == PLAYER_WHITE ? -1 : 1;
    if (checkerCountAt(position, side, target) != 1)
        return false;

    if (position->bar[opponent] > 0) {
        int dice[2] = {die_one, die_two};
        for (int i = 0; i < 2; ++i) {
            int entry = opponentEntryPoint(opponent, dice[i]);
            if (entry == target)
                return true;
            if (position->bar[opponent] == 1 &&
                checkerCountAt(position, side, entry) < 2 &&
                entry + direction * dice[1 - i] == target)
                return true;
        }
        return false;
    }

    for (int source = 0; source < BOARD_POINTS; ++source) {
        if (checkerCountAt(position, opponent, source) == 0)
            continue;
        int distance = direction * (target - source);
        if (distance == die_one || distance == die_two)
            return true;
        if (distance != die_one + die_two)
            continue;

        int middle_one = source + direction * die_one;
        int middle_two = source + direction * die_two;
        if ((middle_one >= 0 && middle_one < BOARD_POINTS &&
             checkerCountAt(position, side, middle_one) < 2) ||
            (middle_two >= 0 && middle_two < BOARD_POINTS &&
             checkerCountAt(position, side, middle_two) < 2))
            return true;
    }
    return false;
}

static int estimateOpponentBlotRisk(const GameState *position, Player side)
{
    int exposed_blots_over_rolls = 0;
    for (int die_one = 1; die_one <= 6; ++die_one) {
        for (int die_two = 1; die_two <= 6; ++die_two) {
            for (int point = 0; point < BOARD_POINTS; ++point) {
                if (opponentCanHitBlot(position, side, point, die_one, die_two))
                    ++exposed_blots_over_rolls;
            }
        }
    }
    return (exposed_blots_over_rolls * 100 + 18) / 36;
}

ComputerChoiceStatus computerChooseEasyTurn(const Turn *turns, size_t turn_count,
                                             ComputerRandomSource random_source,
                                             void *random_context, Turn *chosen)
{
    if (!turns || turn_count == 0)
        return COMPUTER_CHOICE_NO_TURNS;
    if (!random_source || !chosen)
        return COMPUTER_CHOICE_INVALID_INPUT;

    const uint64_t range = UINT64_C(1) << 32;
    const uint64_t limit = range - (range % turn_count);
    uint32_t sample;
    do {
        sample = random_source(random_context);
    } while ((uint64_t)sample >= limit);

    *chosen = turns[(size_t)((uint64_t)sample % turn_count)];
    return COMPUTER_CHOICE_OK;
}

ComputerChoiceStatus computerEvaluateTurn(const GameState *start, const Turn *turn,
                                           ComputerScore *score, GameState *final_state)
{
    if (!start || !turn || !score || !final_state ||
        !gameValidate(start) || start->phase != GAME_MOVE ||
        turn->count < 1 || turn->count > RULES_MAX_TURN_MOVES)
        return COMPUTER_CHOICE_INVALID_INPUT;

    GameState end = *start;
    const Player side = start->side;
    const Player opponent = side == PLAYER_WHITE ? PLAYER_BLACK : PLAYER_WHITE;
    int start_pips = gameCalculatePips(start, side);
    int start_off = start->borne_off[side];
    int start_hits = start->bar[opponent];

    for (int i = 0; i < turn->count; ++i) {
        if (!rulesApplyMove(&end, &turn->moves[i]))
            return COMPUTER_CHOICE_ILLEGAL_TURN;
        if (end.phase == GAME_OVER && i + 1 < turn->count)
            return COMPUTER_CHOICE_ILLEGAL_TURN;
    }

    ComputerScore result = {0};
    result.borne_off = end.borne_off[side] - start_off;
    result.hits = end.bar[opponent] - start_hits;
    result.pips_advanced = start_pips - gameCalculatePips(&end, side);
    result.immediate_win = gameIsWinner(&end, side);
    result.final_blots = countBlots(&end, side);

    for (int point = 0; point < BOARD_POINTS; ++point) {
        int before = checkerCountAt(start, side, point);
        int after = checkerCountAt(&end, side, point);
        if (before < 2 && after >= 2)
            ++result.new_protected_points;
        if (before != 1 && after == 1)
            ++result.new_blots;
        if (isHomePoint(side, point) && before >= 2 && after < 2)
            ++result.broken_home_points;
    }

    for (int point = 0; point < BOARD_POINTS - 1; ++point) {
        bool before_pair = checkerCountAt(start, side, point) >= 2 &&
                           checkerCountAt(start, side, point + 1) >= 2;
        bool after_pair = checkerCountAt(&end, side, point) >= 2 &&
                          checkerCountAt(&end, side, point + 1) >= 2;
        if (!before_pair && after_pair)
            ++result.new_adjacent_pairs;
    }

    result.total =
        result.borne_off * SCORE_BEAR_OFF +
        result.hits * SCORE_HIT +
        result.new_protected_points * SCORE_NEW_POINT +
        result.new_adjacent_pairs * SCORE_NEW_PAIR +
        result.pips_advanced * SCORE_PIP +
        result.new_blots * SCORE_NEW_BLOT +
        result.broken_home_points * SCORE_BROKEN_HOME;

    *score = result;
    *final_state = end;
    return COMPUTER_CHOICE_OK;
}

static bool sequenceComesFirst(const Turn *left, const Turn *right)
{
    int count = left->count < right->count ? left->count : right->count;
    for (int i = 0; i < count; ++i) {
        const Move *a = &left->moves[i];
        const Move *b = &right->moves[i];
        if (a->origin != b->origin) return a->origin < b->origin;
        if (a->destination != b->destination) return a->destination < b->destination;
        if (a->die != b->die) return a->die < b->die;
    }
    return left->count < right->count;
}

ComputerChoiceStatus computerChooseMediumTurn(const GameState *start,
                                               const Turn *turns, size_t turn_count,
                                               Turn *chosen, ComputerScore *chosen_score)
{
    if (!start || !turns || !chosen || !chosen_score ||
        !gameValidate(start) || start->phase != GAME_MOVE)
        return COMPUTER_CHOICE_INVALID_INPUT;
    if (turn_count == 0)
        return COMPUTER_CHOICE_NO_TURNS;

    bool have_candidate = false;
    ComputerScore best_score = {0};
    Turn best_turn = {0};

    for (size_t i = 0; i < turn_count; ++i) {
        ComputerScore score;
        GameState final_state;
        ComputerChoiceStatus status =
            computerEvaluateTurn(start, &turns[i], &score, &final_state);
        if (status != COMPUTER_CHOICE_OK)
            return status;

        bool better = !have_candidate;
        if (have_candidate && score.immediate_win != best_score.immediate_win)
            better = score.immediate_win;
        else if (have_candidate && score.immediate_win == best_score.immediate_win) {
            if (score.total != best_score.total)
                better = score.total > best_score.total;
            else if (score.final_blots != best_score.final_blots)
                better = score.final_blots < best_score.final_blots;
            else
                better = sequenceComesFirst(&turns[i], &best_turn);
        }

        if (better) {
            have_candidate = true;
            best_score = score;
            best_turn = turns[i];
        }
    }

    if (!have_candidate)
        return COMPUTER_CHOICE_ILLEGAL_TURN;
    *chosen = best_turn;
    *chosen_score = best_score;
    return COMPUTER_CHOICE_OK;
}

ComputerChoiceStatus computerChooseHardTurn(const GameState *start,
                                             const Turn *turns, size_t turn_count,
                                             Turn *chosen, ComputerScore *chosen_score)
{
    if (!start || !turns || !chosen || !chosen_score ||
        !gameValidate(start) || start->phase != GAME_MOVE)
        return COMPUTER_CHOICE_INVALID_INPUT;
    if (turn_count == 0)
        return COMPUTER_CHOICE_NO_TURNS;

    bool have_candidate = false;
    ComputerScore best_score = {0};
    Turn best_turn = {0};

    for (size_t i = 0; i < turn_count; ++i) {
        ComputerScore score;
        GameState final_state;
        ComputerChoiceStatus status =
            computerEvaluateTurn(start, &turns[i], &score, &final_state);
        if (status != COMPUTER_CHOICE_OK)
            return status;

        score.expected_blots_hit_per_100_rolls = score.immediate_win
            ? 0 : estimateOpponentBlotRisk(&final_state, start->side);
        score.risk_penalty =
            (score.expected_blots_hit_per_100_rolls * HARD_HIT_RISK_WEIGHT + 50) / 100;
        score.hard_total = score.total - score.risk_penalty;

        bool better = !have_candidate;
        if (have_candidate && score.immediate_win != best_score.immediate_win)
            better = score.immediate_win;
        else if (have_candidate && score.immediate_win == best_score.immediate_win) {
            if (score.hard_total != best_score.hard_total)
                better = score.hard_total > best_score.hard_total;
            else if (score.expected_blots_hit_per_100_rolls !=
                     best_score.expected_blots_hit_per_100_rolls)
                better = score.expected_blots_hit_per_100_rolls <
                         best_score.expected_blots_hit_per_100_rolls;
            else if (score.total != best_score.total)
                better = score.total > best_score.total;
            else if (score.final_blots != best_score.final_blots)
                better = score.final_blots < best_score.final_blots;
            else
                better = sequenceComesFirst(&turns[i], &best_turn);
        }

        if (better) {
            have_candidate = true;
            best_score = score;
            best_turn = turns[i];
        }
    }

    if (!have_candidate)
        return COMPUTER_CHOICE_ILLEGAL_TURN;
    *chosen = best_turn;
    *chosen_score = best_score;
    return COMPUTER_CHOICE_OK;
}

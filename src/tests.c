#include "board_layout.h"
#include "computer.h"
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

typedef struct {
    uint32_t values[4];
    int count;
    int next;
} TestRandom;

static uint32_t scriptedRandom(void *context)
{
    TestRandom *random = (TestRandom *)context;
    if (random->next >= random->count) return 0;
    return random->values[random->next++];
}

static bool turnMatches(const Turn *turn, const Move *expected, int expected_count)
{
    if (turn->count != expected_count) return false;
    for (int i = 0; i < expected_count; ++i) {
        if (turn->moves[i].origin != expected[i].origin ||
            turn->moves[i].destination != expected[i].destination ||
            turn->moves[i].die != expected[i].die)
            return false;
    }
    return true;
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

static void testCompleteTurnsAndComputer(void)
{
    GameState game;
    gameReset(&game);
    game.opening_roll = false;
    game.phase = GAME_MOVE;
    game.dice_count = 2;
    game.dice[0] = 3;
    game.dice[1] = 1;

    static Turn turns[4096];
    size_t turn_count = 0;
    RulesTurnStatus generated =
        rulesGenerateTurns(&game, turns, sizeof(turns) / sizeof(turns[0]), &turn_count);
    CHECK(generated == RULES_TURNS_READY, "complete turn generator succeeds on opening 3-1");
    CHECK(turn_count > 0, "complete turn generator returns candidate sequences");

    Move preferred[] = {
        {7, 4, 3, 0, false},
        {5, 4, 1, 1, false}
    };
    bool found_preferred = false;
    for (size_t i = 0; i < turn_count; ++i) {
        CHECK(turns[i].count == 2, "3-1 sequence uses both available dice");
        if (turnMatches(&turns[i], preferred, 2)) found_preferred = true;
        GameState simulated = game;
        bool legal = true;
        for (int move = 0; move < turns[i].count; ++move)
            if (!rulesApplyMove(&simulated, &turns[i].moves[move])) legal = false;
        CHECK(legal && gameValidate(&simulated),
              "complete generated sequence is legal when replayed");
    }
    CHECK(found_preferred, "generator includes 8-to-5 then 6-to-5");
    CHECK(gameCalculatePips(&game, PLAYER_WHITE) == 167,
          "turn generation leaves the input position unchanged");

    Turn preferred_turn = {
        {{7,4,3,0,false}, {5,4,1,1,false}, {0,0,0,0,false}, {0,0,0,0,false}},
        2
    };
    Turn alternative_turn = {
        {{12,9,3,0,false}, {5,4,1,1,false}, {0,0,0,0,false}, {0,0,0,0,false}},
        2
    };
    ComputerScore preferred_score;
    ComputerScore alternative_score;
    GameState preferred_end;
    GameState alternative_end;
    CHECK(computerEvaluateTurn(&game, &preferred_turn, &preferred_score,
                               &preferred_end) == COMPUTER_CHOICE_OK,
          "evaluate the protected-point 3-1 line");
    CHECK(computerEvaluateTurn(&game, &alternative_turn, &alternative_score,
                               &alternative_end) == COMPUTER_CHOICE_OK,
          "evaluate the two-blot 3-1 line");
    CHECK(preferred_score.pips_advanced == 4 &&
          preferred_score.new_protected_points == 1 &&
          preferred_score.new_adjacent_pairs == 1 &&
          preferred_score.total == 22,
          "protected-point line scores +22 by feature breakdown");
    CHECK(alternative_score.pips_advanced == 4 &&
          alternative_score.new_blots == 2 &&
          alternative_score.total == -12,
          "two-blot line scores -12 by feature breakdown");
    CHECK(gameCalculatePips(&preferred_end, PLAYER_WHITE) == 163 &&
          gameCalculatePips(&alternative_end, PLAYER_WHITE) == 163,
          "both worked lines end at 163 White pips");

    Turn selected;
    ComputerScore selected_score;
    CHECK(computerChooseMediumTurn(&game, turns, turn_count, &selected,
                                   &selected_score) == COMPUTER_CHOICE_OK,
          "Medium chooses among complete legal turns");
    GameState selected_end;
    ComputerScore check_selected_score;
    CHECK(computerEvaluateTurn(&game, &selected, &check_selected_score,
                               &selected_end) == COMPUTER_CHOICE_OK,
          "Medium's selected sequence replays legally");
    CHECK(selected_score.total == 22 &&
          memcmp(selected_end.board, preferred_end.board,
                 sizeof(selected_end.board)) == 0,
          "Medium selects the 22-point protected final position");

    TestRandom random = {{UINT32_MAX, 0, 0, 0}, 2, 0};
    Turn easy;
    CHECK(computerChooseEasyTurn(turns, turn_count, scriptedRandom, &random,
                                 &easy) == COMPUTER_CHOICE_OK,
          "Easy chooser uses an injectable random source");
    CHECK(random.next == 2, "Easy chooser rejects biased out-of-range samples");
    bool selected_is_legal = false;
    for (size_t i = 0; i < turn_count; ++i)
        if (turnMatches(&easy, turns[i].moves, turns[i].count))
            selected_is_legal = true;
    CHECK(selected_is_legal, "Easy selection is one of the generated full turns");

    size_t too_small_count = 99;
    CHECK(rulesGenerateTurns(&game, turns, 1, &too_small_count) ==
          RULES_TURNS_CAPACITY_EXCEEDED && too_small_count == 0,
          "turn-list capacity failure is explicit and never treated as a pass");

    clearGame(&game);
    game.bar[PLAYER_WHITE] = 15;
    game.borne_off[PLAYER_BLACK] = 11;
    game.board[23] = -2;
    game.board[21] = -2;
    game.dice_count = 2;
    game.dice[0] = 1;
    game.dice[1] = 3;
    turn_count = 99;
    CHECK(rulesGenerateTurns(&game, turns, 4096, &turn_count) ==
          RULES_TURNS_NO_MOVES && turn_count == 0,
          "no legal move is distinguished as a forced pass");
    CHECK(computerChooseEasyTurn(turns, 0, scriptedRandom, &random, &easy) ==
          COMPUTER_CHOICE_NO_TURNS,
          "Easy handles an explicitly blocked turn without selecting a move");

    gameReset(&game);
    game.opening_roll = false;
    game.phase = GAME_MOVE;
    game.dice_count = 1;
    game.dice[0] = 3;
    game.die_used[0] = true;
    turn_count = 99;
    CHECK(rulesGenerateTurns(&game, turns, 4096, &turn_count) ==
          RULES_TURNS_COMPLETE && turn_count == 0,
          "an already-completed turn is not mistaken for a forced pass");
}

static void testCombinedCheckerDice(void)
{
    GameState game;
    clearGame(&game);
    game.borne_off[PLAYER_WHITE] = 14;
    game.board[7] = 1;
    game.borne_off[PLAYER_BLACK] = 15;
    game.dice_count = 2;
    game.dice[0] = 3;
    game.dice[1] = 2;

    Turn turns[16];
    size_t turn_count = 0;
    RulesTurnStatus generated =
        rulesGenerateTurns(&game, turns, 16, &turn_count);
    bool found_combined = false;
    for (size_t i = 0; i < turn_count; ++i) {
        if (turns[i].count == 2 &&
            turns[i].moves[0].origin == 7 &&
            turns[i].moves[1].origin == turns[i].moves[0].destination &&
            turns[i].moves[1].destination == 2 &&
            turns[i].moves[0].die + turns[i].moves[1].die == 5) {
            GameState moved = game;
            bool applied = rulesApplyMove(&moved, &turns[i].moves[0]) &&
                rulesApplyMove(&moved, &turns[i].moves[1]);
            found_combined = applied && moved.board[2] == 1;
        }
    }
    CHECK(generated == RULES_TURNS_READY && found_combined,
          "a checker can use 3 and 2 in sequence to move five points");

    game.borne_off[PLAYER_BLACK] = 11;
    game.board[4] = -2;
    game.board[5] = -2;
    turn_count = 0;
    CHECK(rulesGenerateTurns(&game, turns, 16, &turn_count) ==
          RULES_TURNS_NO_MOVES && turn_count == 0,
          "a combined move is unavailable when both intermediate points are blocked");
}

static void testHardDifficulty(void)
{
    static Turn turns[4096];
    bool hardAvoidsRisk = false;
    for (int die_one = 1; die_one <= 6 && !hardAvoidsRisk; ++die_one) {
        for (int die_two = die_one; die_two <= 6 && !hardAvoidsRisk; ++die_two) {
            GameState game;
            gameReset(&game);
            game.opening_roll = false;
            game.phase = GAME_MOVE;
            game.dice_count = die_one == die_two ? 4 : 2;
            for (int i = 0; i < game.dice_count; ++i)
                game.dice[i] = i % 2 == 0 ? die_one : die_two;

            size_t turn_count = 0;
            if (rulesGenerateTurns(&game, turns, 4096, &turn_count) !=
                RULES_TURNS_READY)
                continue;

            Turn medium;
            ComputerScore medium_score;
            if (computerChooseMediumTurn(&game, turns, turn_count, &medium,
                                         &medium_score) != COMPUTER_CHOICE_OK)
                continue;

            Turn measured_medium;
            ComputerScore medium_risk;
            if (computerChooseHardTurn(&game, &medium, 1, &measured_medium,
                                       &medium_risk) != COMPUTER_CHOICE_OK)
                continue;

            Turn hard;
            ComputerScore hard_score;
            if (computerChooseHardTurn(&game, turns, turn_count, &hard,
                                       &hard_score) != COMPUTER_CHOICE_OK)
                continue;
            hardAvoidsRisk =
                hard_score.expected_blots_hit_per_100_rolls <
                    medium_risk.expected_blots_hit_per_100_rolls &&
                !turnMatches(&hard, medium.moves, medium.count);
        }
    }
    CHECK(hardAvoidsRisk,
          "Hard can choose a safer legal turn than Medium's positional choice");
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
    testCompleteTurnsAndComputer();
    testCombinedCheckerDice();
    testHardDifficulty();
    testHitsAndBearingOff();
    testBlackAndDoubles();
    testOpeningRollCombinations();
    printf("\n%d checks, %d failure(s)\n", checks, failures);
    return failures == 0 ? 0 : 1;
}

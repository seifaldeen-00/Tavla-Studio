#ifndef BOARD_LAYOUT_H
#define BOARD_LAYOUT_H

typedef enum {
    BOARD_HIT_NONE,
    BOARD_HIT_POINT,
    BOARD_HIT_BAR,
    BOARD_HIT_WHITE_TRAY,
    BOARD_HIT_BLACK_TRAY
} BoardHitKind;

typedef struct {
    BoardHitKind kind;
    int point_number;
} BoardHit;

typedef struct {
    float left;
    float right;
    float top;
    float bottom;
    float bar_left;
    float bar_right;
    float point_width;
} BoardLayout;

BoardLayout boardLayoutDefault(void);
BoardHit boardLayoutHitTest(BoardLayout layout, float x, float y);
int boardLayoutPointIndex(int point_number);
float boardLayoutPointCenterX(BoardLayout layout, int point_number);
void boardLayoutScreenToVirtual(int screen_width, int screen_height,
                                float screen_x, float screen_y,
                                float *virtual_x, float *virtual_y);

#endif

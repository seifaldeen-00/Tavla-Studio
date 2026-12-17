#include "board_layout.h"

BoardLayout boardLayoutDefault(void)
{
    BoardLayout layout;
    layout.left = 230.0f;
    layout.right = 1012.0f;
    layout.top = 12.0f;
    layout.bottom = 708.0f;
    layout.bar_left = 570.0f;
    layout.bar_right = 672.0f;
    layout.point_width = (layout.bar_left - layout.left) / 6.0f;
    return layout;
}

BoardHit boardLayoutHitTest(BoardLayout layout, float x, float y)
{
    BoardHit hit = {BOARD_HIT_NONE, 0};
    if (y < layout.top || y > layout.bottom)
        return hit;

    if (x >= layout.bar_left && x <= layout.bar_right) {
        hit.kind = BOARD_HIT_BAR;
        return hit;
    }

    if (x >= 218.0f && x < layout.left) {
        hit.kind = BOARD_HIT_WHITE_TRAY;
        return hit;
    }
    if (x > layout.right && x <= 1024.0f) {
        hit.kind = BOARD_HIT_BLACK_TRAY;
        return hit;
    }

    int col;
    int number;
    if (x >= layout.left && x < layout.bar_left) {
        col = (int)((x - layout.left) / layout.point_width);
        if (col < 0 || col >= 6) return hit;
        if (y < 360.0f)
            number = 13 + col;
        else
            number = 12 - col;
    } else if (x > layout.bar_right && x <= layout.right) {
        float right_width = (layout.right - layout.bar_right) / 6.0f;
        col = (int)((x - layout.bar_right) / right_width);
        if (col < 0 || col >= 6) return hit;
        if (y < 360.0f)
            number = 19 + col;
        else
            number = 6 - col;
    } else {
        return hit;
    }

    if ((y > 312.0f && y < 408.0f) || number < 1 || number > 24)
        return hit;
    hit.kind = BOARD_HIT_POINT;
    hit.point_number = number;
    return hit;
}

int boardLayoutPointIndex(int point_number)
{
    return point_number >= 1 && point_number <= 24 ? point_number - 1 : -1;
}

float boardLayoutPointCenterX(BoardLayout layout, int point_number)
{
    if (point_number >= 13 && point_number <= 18)
        return layout.left + (point_number - 13 + 0.5f) * layout.point_width;
    if (point_number >= 19 && point_number <= 24) {
        float width = (layout.right - layout.bar_right) / 6.0f;
        return layout.bar_right + (point_number - 19 + 0.5f) * width;
    }
    if (point_number >= 7 && point_number <= 12)
        return layout.left + (12 - point_number + 0.5f) * layout.point_width;
    if (point_number >= 1 && point_number <= 6) {
        float width = (layout.right - layout.bar_right) / 6.0f;
        return layout.bar_right + (6 - point_number + 0.5f) * width;
    }
    return -1.0f;
}

void boardLayoutScreenToVirtual(int screen_width, int screen_height,
                                float screen_x, float screen_y,
                                float *virtual_x, float *virtual_y)
{
    float scale_x = (float)screen_width / 1280.0f;
    float scale_y = (float)screen_height / 720.0f;
    float scale = scale_x < scale_y ? scale_x : scale_y;
    if (scale <= 0.0f) scale = 1.0f;
    float offset_x = ((float)screen_width - 1280.0f * scale) / 2.0f;
    float offset_y = ((float)screen_height - 720.0f * scale) / 2.0f;
    if (virtual_x) *virtual_x = (screen_x - offset_x) / scale;
    if (virtual_y) *virtual_y = (screen_y - offset_y) / scale;
}

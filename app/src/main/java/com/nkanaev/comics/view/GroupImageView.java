package com.nkanaev.comics.view;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.ImageView;

public class GroupImageView extends ImageView {
    // 0.0f = top-aligned, 0.5f = dead center, 1.0f = bottom-aligned
    private static final float VERTICAL_BIAS = 0.5f;

    public GroupImageView(Context context) {
        super(context);
        setScaleType(ScaleType.MATRIX);
    }

    public GroupImageView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        setScaleType(ScaleType.MATRIX);
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        scale();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int width = getMeasuredWidth();
        // Change 9 / 16 to 3 / 4 if you want a slightly taller card
        setMeasuredDimension(width, width * 9 / 16);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        scale();
    }

    private void scale() {
        Drawable drawable = getDrawable();
        if (drawable == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }

        int imgWidth = drawable.getIntrinsicWidth();
        int imgHeight = drawable.getIntrinsicHeight();
        if (imgWidth <= 0 || imgHeight <= 0) {
            return;
        }

        float viewWidth = getWidth();
        float viewHeight = getHeight();

        float scale;
        float dx = 0f;
        float dy = 0f;

        // Fill the entire card cleanly without leaving empty gaps on any side
        if (imgWidth * viewHeight > viewWidth * imgHeight) {
            scale = viewHeight / (float) imgHeight;
            dx = (viewWidth - imgWidth * scale) * 0.5f;
        } else {
            scale = viewWidth / (float) imgWidth;
            dy = (viewHeight - imgHeight * scale) * VERTICAL_BIAS;
        }

        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(dx, dy);
        setImageMatrix(matrix);
    }
}
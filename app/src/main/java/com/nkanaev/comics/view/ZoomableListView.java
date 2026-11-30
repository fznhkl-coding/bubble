package com.nkanaev.comics.view;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ListView;

public class ZoomableListView extends ListView {
    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 3.0f;

    private ScaleGestureDetector mScaleDetector;
    private GestureDetector mDoubleTapDetector;

    private float mScaleFactor = 1.0f;
    private float mTranslateX = 0f;
    private float mLastTouchX = 0f;
    private int mActivePointerId = MotionEvent.INVALID_POINTER_ID;

    public ZoomableListView(Context context) {
        super(context);
        init(context);
    }

    public ZoomableListView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ZoomableListView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        mScaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        mDoubleTapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (mScaleFactor > 1.0f) {
                    // Reset zoom on double-tap
                    mScaleFactor = 1.0f;
                    mTranslateX = 0f;
                } else {
                    // Zoom in 2x centered on tap
                    mScaleFactor = 2.0f;
                    mTranslateX = (getWidth() / 2f - e.getX()) * (mScaleFactor - 1f);
                    clampTranslation();
                }
                invalidate();
                return true;
            }
        });
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        mScaleDetector.onTouchEvent(ev);
        mDoubleTapDetector.onTouchEvent(ev);

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                mLastTouchX = ev.getX();
                mActivePointerId = ev.getPointerId(0);
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!mScaleDetector.isInProgress() && mScaleFactor > 1.0f) {
                    int pointerIndex = ev.findPointerIndex(mActivePointerId);
                    if (pointerIndex != -1) {
                        float x = ev.getX(pointerIndex);
                        float dx = x - mLastTouchX;
                        mTranslateX += dx;
                        clampTranslation();
                        mLastTouchX = x;
                        invalidate();
                    }
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                mActivePointerId = MotionEvent.INVALID_POINTER_ID;
                break;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int pointerIndex = ev.getActionIndex();
                int pointerId = ev.getPointerId(pointerIndex);
                if (pointerId == mActivePointerId) {
                    int newPointerIndex = (pointerIndex == 0) ? 1 : 0;
                    mLastTouchX = ev.getX(newPointerIndex);
                    mActivePointerId = ev.getPointerId(newPointerIndex);
                }
                break;
            }
        }

        return super.onTouchEvent(ev);
    }

    private void clampTranslation() {
        float maxTranslateX = getWidth() * (mScaleFactor - 1f);
        if (mTranslateX > 0f) {
            mTranslateX = 0f;
        } else if (mTranslateX < -maxTranslateX) {
            mTranslateX = -maxTranslateX;
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(mTranslateX, 0f);
        canvas.scale(mScaleFactor, mScaleFactor);
        super.dispatchDraw(canvas);
        canvas.restore();
    }

    private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float prevScale = mScaleFactor;
            mScaleFactor *= detector.getScaleFactor();
            mScaleFactor = Math.max(MIN_SCALE, Math.min(mScaleFactor, MAX_SCALE));

            if (mScaleFactor == 1.0f) {
                mTranslateX = 0f;
            } else {
                // Keep horizontal zoom anchored around the user's fingers
                float scaleChange = mScaleFactor / prevScale;
                mTranslateX = detector.getFocusX() - (detector.getFocusX() - mTranslateX) * scaleChange;
                clampTranslation();
            }

            invalidate();
            return true;
        }
    }
}
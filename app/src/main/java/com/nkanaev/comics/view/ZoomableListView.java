package com.nkanaev.comics.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.animation.DecelerateInterpolator;
import android.widget.ListView;

public class ZoomableListView extends ListView {
    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 3.5f;
    private static final float DOUBLE_TAP_SCALE = 2.2f;

    private ScaleGestureDetector mScaleDetector;
    private GestureDetector mDoubleTapDetector;
    private ValueAnimator mZoomAnimator;

    private float mScaleFactor = 1.0f;
    private float mTranslateX = 0f;
    private float mTranslateY = 0f;

    private float mLastTouchX = 0f;
    private float mLastTouchY = 0f;
    private float mVirtualListY = 0f;
    private int mActivePointerId = MotionEvent.INVALID_POINTER_ID;
    private boolean mWasScaling = false;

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
                if (mScaleFactor > 1.05f) {
                    animateZoom(mScaleFactor, 1.0f, mTranslateX, 0f, mTranslateY, 0f);
                } else {
                    float targetScale = DOUBLE_TAP_SCALE;
                    float targetX = e.getX() * (1f - targetScale);
                    float targetY = e.getY() * (1f - targetScale);

                    float maxTx = getWidth() * (targetScale - 1f);
                    float maxTy = getHeight() * (targetScale - 1f);
                    targetX = Math.max(-maxTx, Math.min(0f, targetX));
                    targetY = Math.max(-maxTy, Math.min(0f, targetY));

                    animateZoom(mScaleFactor, targetScale, mTranslateX, targetX, mTranslateY, targetY);
                }
                return true;
            }
        });
    }

    private void animateZoom(final float startScale, final float endScale,
                             final float startX, final float endX,
                             final float startY, final float endY) {
        if (mZoomAnimator != null && mZoomAnimator.isRunning()) {
            mZoomAnimator.cancel();
        }
        mZoomAnimator = ValueAnimator.ofFloat(0f, 1f);
        mZoomAnimator.setDuration(200);
        mZoomAnimator.setInterpolator(new DecelerateInterpolator());
        mZoomAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float t = (Float) animation.getAnimatedValue();
                mScaleFactor = startScale + (endScale - startScale) * t;
                mTranslateX = startX + (endX - startX) * t;
                mTranslateY = startY + (endY - startY) * t;
                invalidate();
            }
        });
        mZoomAnimator.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        mScaleDetector.onTouchEvent(ev);
        mDoubleTapDetector.onTouchEvent(ev);

        final int action = ev.getActionMasked();

        // Prevent ListView from jumping vertically while pinching with 2 fingers
        if (mScaleDetector.isInProgress() || ev.getPointerCount() > 1) {
            mWasScaling = true;
            return true;
        }

        // Absorb the leftover single-finger drag right after lifting the second finger
        if (mWasScaling) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mWasScaling = false;
                mActivePointerId = MotionEvent.INVALID_POINTER_ID;
            } else if (action == MotionEvent.ACTION_MOVE && ev.getPointerCount() == 1) {
                mLastTouchX = ev.getX();
                mLastTouchY = ev.getY();
                mVirtualListY = ev.getY();
                mActivePointerId = ev.getPointerId(0);
                mWasScaling = false;
            }
            return true;
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                mLastTouchX = ev.getX();
                mLastTouchY = ev.getY();
                mVirtualListY = ev.getY();
                mActivePointerId = ev.getPointerId(0);
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (mScaleFactor > 1.0f) {
                    int pointerIndex = ev.findPointerIndex(mActivePointerId);
                    if (pointerIndex != -1) {
                        float x = ev.getX(pointerIndex);
                        float y = ev.getY(pointerIndex);
                        float dx = x - mLastTouchX;
                        float dy = y - mLastTouchY;

                        // 1. Update horizontal pan directly (1:1 screen pixels)
                        mTranslateX += dx;

                        // 2. Update vertical pan within the zoomed viewport first
                        float maxTy = getHeight() * (mScaleFactor - 1f);
                        float nextTy = mTranslateY + dy;
                        float overflowDy = 0f;

                        if (nextTy > 0f) {
                            overflowDy = nextTy;
                            mTranslateY = 0f;
                        } else if (nextTy < -maxTy) {
                            overflowDy = nextTy + maxTy;
                            mTranslateY = -maxTy;
                        } else {
                            mTranslateY = nextTy;
                        }

                        clampTranslation();
                        mLastTouchX = x;
                        mLastTouchY = y;
                        invalidate();

                        // 3. Only feed vertical overflow (scaled down by 1/mScaleFactor) to ListView
                        if (overflowDy != 0f) {
                            mVirtualListY += (overflowDy / mScaleFactor);
                            MotionEvent scaledEv = MotionEvent.obtain(ev);
                            scaledEv.setLocation(x, mVirtualListY);
                            boolean handled = super.onTouchEvent(scaledEv);
                            scaledEv.recycle();
                            return handled;
                        }
                        return true;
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
                    mLastTouchY = ev.getY(newPointerIndex);
                    mVirtualListY = ev.getY(newPointerIndex);
                    mActivePointerId = ev.getPointerId(newPointerIndex);
                }
                break;
            }
        }

        if (mScaleFactor > 1.0f && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            MotionEvent scaledUp = MotionEvent.obtain(ev);
            scaledUp.setLocation(ev.getX(), mVirtualListY);
            boolean handled = super.onTouchEvent(scaledUp);
            scaledUp.recycle();
            return handled;
        }

        return super.onTouchEvent(ev);
    }

    private void clampTranslation() {
        float maxTx = getWidth() * (mScaleFactor - 1f);
        float maxTy = getHeight() * (mScaleFactor - 1f);

        if (mTranslateX > 0f) mTranslateX = 0f;
        else if (mTranslateX < -maxTx) mTranslateX = -maxTx;

        if (mTranslateY > 0f) mTranslateY = 0f;
        else if (mTranslateY < -maxTy) mTranslateY = -maxTy;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        canvas.save();
        canvas.translate(mTranslateX, mTranslateY);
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

            if (mScaleFactor <= 1.01f) {
                mScaleFactor = 1.0f;
                mTranslateX = 0f;
                mTranslateY = 0f;
            } else {
                float scaleChange = mScaleFactor / prevScale;
                mTranslateX = detector.getFocusX() - (detector.getFocusX() - mTranslateX) * scaleChange;
                mTranslateY = detector.getFocusY() - (detector.getFocusY() - mTranslateY) * scaleChange;
                clampTranslation();
            }

            invalidate();
            return true;
        }
    }
}
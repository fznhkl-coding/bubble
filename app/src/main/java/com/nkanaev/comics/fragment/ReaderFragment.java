package com.nkanaev.comics.fragment;

import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.content.Context;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.Toolbar;
import android.util.SparseArray;
import android.view.*;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import android.support.v4.app.Fragment;
import android.support.v4.view.ViewPager;
import android.support.v4.view.PagerAdapter;

import com.nkanaev.comics.Constants;
import com.nkanaev.comics.R;
import com.nkanaev.comics.managers.LocalComicHandler;
import com.nkanaev.comics.managers.Utils;
import com.nkanaev.comics.model.Comic;
import com.nkanaev.comics.model.Storage;
import com.nkanaev.comics.parsers.ParserFactory;
import com.nkanaev.comics.parsers.RarParser;
import com.nkanaev.comics.view.PageImageView;
import com.nkanaev.comics.parsers.Parser;

import com.squareup.picasso.*;

import java.io.File;
import java.io.FileFilter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;


public class ReaderFragment extends Fragment implements View.OnTouchListener {
    public static final int RESULT = 1;

    public static final String RESULT_CURRENT_PAGE = "fragment.reader.currentpage";

    public static final String PARAM_HANDLER = "PARAM_HANDLER";
    public static final String PARAM_MODE = "PARAM_MODE";
    private static final String SETTINGS_WEBTOON_MODE = "SETTINGS_WEBTOON_MODE";

    private ViewPager mViewPager;
    private ListView mWebtoonListView;
    private LinearLayout mPageNavLayout;
    private SeekBar mPageSeekBar;
    private TextView mPageNavTextView;
    private ImageButton mPrevChapterButton;
    private ImageButton mNextChapterButton;
    private ComicPagerAdapter mPagerAdapter;
    private WebtoonAdapter mWebtoonAdapter;
    private SharedPreferences mPreferences;
    private GestureDetector mGestureDetector;

    private final static HashMap<Integer, Constants.PageViewMode> RESOURCE_VIEW_MODE;
    private boolean mIsFullscreen;
    private boolean mIsWebtoonMode;
    private int mCurrentPage;
    private String mFilename;
    private Constants.PageViewMode mPageViewMode;

    private Parser mParser;
    private Picasso mPicasso;
    private LocalComicHandler mComicHandler;
    private SparseArray<Target> mTargets = new SparseArray<>();

    private Mode mMode;
    private Comic mComic;
    private Comic mPrevComic;
    private Comic mNextComic;
    private File mPrevFile;
    private File mNextFile;

    private boolean mUserHasScrolled = false;

    public enum Mode {
        MODE_LIBRARY,
        MODE_BROWSER;
    }

    static {
        RESOURCE_VIEW_MODE = new HashMap<Integer, Constants.PageViewMode>();
        RESOURCE_VIEW_MODE.put(R.id.view_mode_aspect_fill, Constants.PageViewMode.ASPECT_FILL);
        RESOURCE_VIEW_MODE.put(R.id.view_mode_aspect_fit, Constants.PageViewMode.ASPECT_FIT);
        RESOURCE_VIEW_MODE.put(R.id.view_mode_fit_width, Constants.PageViewMode.FIT_WIDTH);
    }

    public static ReaderFragment create(int comicId) {
        ReaderFragment fragment = new ReaderFragment();
        Bundle args = new Bundle();
        args.putSerializable(PARAM_MODE, Mode.MODE_LIBRARY);
        args.putInt(PARAM_HANDLER, comicId);
        fragment.setArguments(args);
        return fragment;
    }

    public static ReaderFragment create(File comicpath) {
        ReaderFragment fragment = new ReaderFragment();
        Bundle args = new Bundle();
        args.putSerializable(PARAM_MODE, Mode.MODE_BROWSER);
        args.putSerializable(PARAM_HANDLER, comicpath);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle bundle = getArguments();
        mMode = (Mode) bundle.getSerializable(PARAM_MODE);

        File file = null;
        if (mMode == Mode.MODE_LIBRARY) {
            int comicId = bundle.getInt(PARAM_HANDLER);
            Storage storage = Storage.getStorage(getActivity());
            mComic = storage.getComic(comicId);
            file = mComic.getFile();
            mCurrentPage = mComic.getCurrentPage();
            findAdjacentLibraryComics(storage, mComic);
        }
        else if (mMode == Mode.MODE_BROWSER) {
            file = (File) bundle.getSerializable(PARAM_HANDLER);
            findAdjacentBrowserFiles(file);
        }
        mParser = ParserFactory.create(file);
        mFilename = file.getName();

        mCurrentPage = Math.max(1, Math.min(mCurrentPage, mParser.numPages()));

        mComicHandler = new LocalComicHandler(mParser);
        int maxMemory = (int) (Runtime.getRuntime().maxMemory());
        int cacheSize = maxMemory / 6;
        mPicasso = new Picasso.Builder(getActivity())
                .addRequestHandler(mComicHandler)
                .memoryCache(new LruCache(cacheSize))
                .build();
        mPagerAdapter = new ComicPagerAdapter();
        mWebtoonAdapter = new WebtoonAdapter();
        mGestureDetector = new GestureDetector(getActivity(), new MyTouchListener());

        mPreferences = getActivity().getSharedPreferences(Constants.SETTINGS_NAME, 0);
        int viewModeInt = mPreferences.getInt(
                Constants.SETTINGS_PAGE_VIEW_MODE,
                Constants.PageViewMode.ASPECT_FIT.native_int);
        mPageViewMode = Constants.PageViewMode.values()[viewModeInt];
        mIsWebtoonMode = mPreferences.getBoolean(SETTINGS_WEBTOON_MODE, false);

        // workaround: extract rar archive
        if (mParser instanceof RarParser) {
            File cacheDir = new File(getActivity().getExternalCacheDir(), "c");
            if (!cacheDir.exists()) {
                cacheDir.mkdir();
            }
            else {
                for (File f : cacheDir.listFiles()) {
                    f.delete();
                }
            }
            ((RarParser)mParser).setCacheDirectory(cacheDir);
        }

        setHasOptionsMenu(true);
    }

    private void findAdjacentLibraryComics(Storage storage, Comic current) {
        File parentDir = current.getFile().getParentFile();
        if (parentDir == null) return;

        ArrayList<Comic> seriesComics = storage.listComics(parentDir.getAbsolutePath());
        Collections.sort(seriesComics);

        for (int i = 0; i < seriesComics.size(); i++) {
            if (seriesComics.get(i).getId() == current.getId()) {
                if (i > 0) mPrevComic = seriesComics.get(i - 1);
                if (i < seriesComics.size() - 1) mNextComic = seriesComics.get(i + 1);
                break;
            }
        }
    }

    private void findAdjacentBrowserFiles(File currentFile) {
        File parentDir = currentFile.getParentFile();
        if (parentDir == null || !parentDir.canRead()) return;

        File[] files = parentDir.listFiles(new FileFilter() {
            @Override
            public boolean accept(File f) {
                if (!f.isFile()) return false;
                String name = f.getName().toLowerCase();
                return name.endsWith(".cbz") || name.endsWith(".cbr")
                        || name.endsWith(".zip") || name.endsWith(".rar");
            }
        });

        if (files == null) return;
        List<File> sortedFiles = new ArrayList<>(Arrays.asList(files));
        Collections.sort(sortedFiles);

        for (int i = 0; i < sortedFiles.size(); i++) {
            if (sortedFiles.get(i).equals(currentFile)) {
                if (i > 0) mPrevFile = sortedFiles.get(i - 1);
                if (i < sortedFiles.size() - 1) mNextFile = sortedFiles.get(i + 1);
                break;
            }
        }
    }

    private boolean hasPreviousChapter() {
        return mPrevComic != null || mPrevFile != null;
    }

    private boolean hasNextChapter() {
        return mNextComic != null || mNextFile != null;
    }

    private void openPreviousChapter() {
        if (!hasPreviousChapter()) return;
        if (mComic != null) mComic.setCurrentPage(getCurrentPage());

        ReaderFragment prevFragment = (mMode == Mode.MODE_LIBRARY)
                ? ReaderFragment.create(mPrevComic.getId())
                : ReaderFragment.create(mPrevFile);
        swapReaderFragment(prevFragment);
    }

    private void openNextChapter() {
        if (!hasNextChapter()) return;
        if (mComic != null) mComic.setCurrentPage(getCurrentPage());

        ReaderFragment nextFragment = (mMode == Mode.MODE_LIBRARY)
                ? ReaderFragment.create(mNextComic.getId())
                : ReaderFragment.create(mNextFile);
        swapReaderFragment(nextFragment);
    }

    private void swapReaderFragment(ReaderFragment newFragment) {
        getActivity().getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content_frame_reader, newFragment)
                .commit();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final View view = inflater.inflate(R.layout.fragment_reader, container, false);

        final Toolbar toolbar = (Toolbar) getActivity().findViewById(R.id.toolbar_reader);
        if (toolbar != null && Utils.isKitKatOrLater()) {
            int statusBarHeight = getStatusBarHeight();
            toolbar.setPadding(
                    toolbar.getPaddingLeft(),
                    statusBarHeight,
                    toolbar.getPaddingRight(),
                    toolbar.getPaddingBottom()
            );
        }

        mPageNavLayout = (LinearLayout) view.findViewById(R.id.pageNavLayout);
        mPageNavTextView = (TextView) mPageNavLayout.findViewById(R.id.pageNavTextView);
        mPrevChapterButton = (ImageButton) mPageNavLayout.findViewById(R.id.prevChapterButton);
        mNextChapterButton = (ImageButton) mPageNavLayout.findViewById(R.id.nextChapterButton);

        mPrevChapterButton.setEnabled(hasPreviousChapter());
        mPrevChapterButton.setAlpha(hasPreviousChapter() ? 1.0f : 0.3f);
        mPrevChapterButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPreviousChapter();
            }
        });

        mNextChapterButton.setEnabled(hasNextChapter());
        mNextChapterButton.setAlpha(hasNextChapter() ? 1.0f : 0.3f);
        mNextChapterButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNextChapter();
            }
        });
        mPageSeekBar = (SeekBar) mPageNavLayout.findViewById(R.id.pageSeekBar);
        mPageSeekBar.setMax(mParser.numPages() - 1);
        mPageSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser)
                    setCurrentPage(progress + 1);
            }
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                mPicasso.pauseTag(ReaderFragment.this.getActivity());
            }
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                mPicasso.resumeTag(ReaderFragment.this.getActivity());
            }
        });
        mViewPager = (ViewPager) view.findViewById(R.id.viewPager);
        mViewPager.setAdapter(mPagerAdapter);
        mViewPager.setOffscreenPageLimit(3);
        mViewPager.setOnTouchListener(this);
        mViewPager.setOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (!mIsWebtoonMode) {
                    updateNavUI(position + 1);
                }
            }
        });
        mWebtoonListView = (ListView) view.findViewById(R.id.webtoonListView);
        mWebtoonListView.setAdapter(mWebtoonAdapter);
        mWebtoonListView.setOnTouchListener(this);
        mWebtoonListView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                if (scrollState == SCROLL_STATE_TOUCH_SCROLL || scrollState == SCROLL_STATE_FLING) {
                    mUserHasScrolled = true;
                }

                if (scrollState == SCROLL_STATE_FLING) {
                    mPicasso.pauseTag(ReaderFragment.this.getActivity());
                } else {
                    mPicasso.resumeTag(ReaderFragment.this.getActivity());
                }
            }

            @Override
            public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                if (mIsWebtoonMode && totalItemCount > 0) {
                    int lastVisibleItem = firstVisibleItem + visibleItemCount - 1;
                    View lastChild = view.getChildAt(visibleItemCount - 1);

                    boolean atBottom = (lastVisibleItem == totalItemCount - 1)
                            && lastChild != null
                            && (lastChild.getBottom() <= view.getHeight());

                    if (atBottom) {
                        updateNavUI(totalItemCount);
                    } else {
                        updateNavUI(firstVisibleItem + 1);
                    }
                }
            }
        });
        if (Utils.isKitKatOrLater()) {
            int navBarHeight = getNavigationBarHeight();
            if (navBarHeight > 0) {
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mPageNavLayout.getLayoutParams();
                params.bottomMargin = navBarHeight;
                mPageNavLayout.setLayoutParams(params);
            }
        }
        applyReaderMode();
        if (mCurrentPage != -1) {
            setCurrentPage(mCurrentPage);
            mCurrentPage = -1;
        }
        setFullscreen(true);
        getActivity().setTitle(mFilename);
        return view;
    }
    private void applyReaderMode() {
        if (mIsWebtoonMode) {
            mViewPager.setVisibility(View.GONE);
            mWebtoonListView.setVisibility(View.VISIBLE);
        } else {
            mWebtoonListView.setVisibility(View.GONE);
            mViewPager.setVisibility(View.VISIBLE);
        }
    }
    @Override
    public void onCreateOptionsMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.reader, menu);
        MenuItem webtoonItem = menu.findItem(R.id.view_mode_webtoon);
        if (webtoonItem != null) {
            webtoonItem.setChecked(mIsWebtoonMode);
        }
        switch (mPageViewMode) {
            case ASPECT_FILL:
                menu.findItem(R.id.view_mode_aspect_fill).setChecked(true);
                break;
            case ASPECT_FIT:
                menu.findItem(R.id.view_mode_aspect_fit).setChecked(true);
                break;
            case FIT_WIDTH:
                menu.findItem(R.id.view_mode_fit_width).setChecked(true);
                break;
        }
    }
    @Override
    public void onResume() {
        super.onResume();
        setFullscreen(mIsFullscreen, false);
    }
    @Override
    public void onPause() {
        if (mComic != null) {
            mComic.setCurrentPage(getCurrentPage());
        }
        super.onPause();
    }
    @Override
    public void onDestroy() {
        try {
            mParser.destroy();
        }
        catch (Exception e) {
            e.printStackTrace();
        }
        mPicasso.shutdown();
        super.onDestroy();
    }
    @Override
    public boolean onTouch(View v, MotionEvent event) {
        mGestureDetector.onTouchEvent(event);
        return false;
    }
    public int getCurrentPage() {
        if (mIsWebtoonMode && mWebtoonListView != null) {
            int total = mParser.numPages();
            int visibleCount = mWebtoonListView.getChildCount();
            if (visibleCount > 0 && mWebtoonListView.getLastVisiblePosition() == total - 1) {
                View lastChild = mWebtoonListView.getChildAt(visibleCount - 1);
                if (lastChild != null && lastChild.getBottom() <= mWebtoonListView.getHeight()) {
                    return total;
                }
            }
            return mWebtoonListView.getFirstVisiblePosition() + 1;
        }
        return mViewPager.getCurrentItem() + 1;
    }
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch(item.getItemId()) {
            case R.id.view_mode_webtoon:
                int savedPage = getCurrentPage();
                mIsWebtoonMode = !mIsWebtoonMode;
                item.setChecked(mIsWebtoonMode);
                mPreferences.edit().putBoolean(SETTINGS_WEBTOON_MODE, mIsWebtoonMode).apply();
                applyReaderMode();
                setCurrentPage(savedPage);
                return true;
            case R.id.view_mode_aspect_fill:
            case R.id.view_mode_aspect_fit:
            case R.id.view_mode_fit_width:
                item.setChecked(true);
                mPageViewMode = RESOURCE_VIEW_MODE.get(item.getItemId());
                SharedPreferences.Editor editor = mPreferences.edit();
                editor.putInt(Constants.SETTINGS_PAGE_VIEW_MODE, mPageViewMode.native_int);
                editor.apply();
                updatePageViews(mViewPager);
                break;
        }
        return super.onOptionsItemSelected(item);
    }
    private void setCurrentPage(final int page) {
        final int targetPage = Math.max(1, Math.min(page, mParser.numPages()));
        if (mIsWebtoonMode) {
            final int targetIndex = targetPage - 1;
            mWebtoonListView.setSelection(targetIndex);

            // Re-anchor after initial layout/image heights settle so above-viewport strips don't push the target down
            mWebtoonListView.post(new Runnable() {
                @Override
                public void run() {
                    if (mWebtoonListView == null) return;
                    if (targetPage == mParser.numPages()) {
                        // Pin strictly to the very bottom edge of the final strip
                        mWebtoonListView.setSelectionFromTop(targetIndex, -10000);
                    } else {
                        mWebtoonListView.setSelection(targetIndex);
                    }
                    updateNavUI(targetPage);
                }
            });
        } else {
            mViewPager.setCurrentItem(targetPage - 1);
        }
        updateNavUI(targetPage);
    }
    private void updateNavUI(int page) {
        String navPage = page + "/" + mParser.numPages();
        mPageNavTextView.setText(navPage);
        mPageSeekBar.setProgress(page - 1);
    }
    private static class WebtoonViewHolder {
        ImageView imageView;
        ProgressBar progressBar;
    }

    private class WebtoonAdapter extends BaseAdapter {
        private static final int PRELOAD_AHEAD = 3;

        @Override
        public int getCount() {
            return mParser.numPages();
        }

        @Override
        public Object getItem(int position) {
            return position;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            final WebtoonViewHolder holder;
            if (convertView == null) {
                convertView = LayoutInflater.from(getActivity())
                        .inflate(R.layout.fragment_reader_webtoon_page, parent, false);
                holder = new WebtoonViewHolder();
                holder.imageView = (ImageView) convertView.findViewById(R.id.webtoonImageView);
                holder.progressBar = (ProgressBar) convertView.findViewById(R.id.webtoonProgressBar);
                convertView.setTag(holder);
            } else {
                holder = (WebtoonViewHolder) convertView.getTag();
                mPicasso.cancelRequest(holder.imageView);
            }

            holder.imageView.setVisibility(View.GONE);
            holder.progressBar.setVisibility(View.VISIBLE);

            final int screenWidth = getResources().getDisplayMetrics().widthPixels;

            mPicasso.load(mComicHandler.getPageUri(position))
                    .resize(screenWidth, 0)
                    .onlyScaleDown()
                    .config(Bitmap.Config.RGB_565)
                    .tag(getActivity())
                    .into(holder.imageView, new Callback() {
                        @Override
                        public void onSuccess() {
                            holder.progressBar.setVisibility(View.GONE);
                            holder.imageView.setVisibility(View.VISIBLE);
                            if (!mUserHasScrolled && mPageSeekBar.getProgress() + 1 == mParser.numPages()) {
                                mWebtoonListView.setSelectionFromTop(mParser.numPages() - 1, -10000);
                            }
                        }

                        @Override
                        public void onError() {
                            holder.progressBar.setVisibility(View.GONE);
                        }
                    });

            // Preload the next 3 pages in the background
            for (int i = 1; i <= PRELOAD_AHEAD; i++) {
                int nextPos = position + i;
                if (nextPos < mParser.numPages()) {
                    mPicasso.load(mComicHandler.getPageUri(nextPos))
                            .resize(screenWidth, 0)
                            .onlyScaleDown()
                            .config(Bitmap.Config.RGB_565)
                            .tag(getActivity())
                            .fetch();
                }
            }

            return convertView;
        }
    }
    private class ComicPagerAdapter extends PagerAdapter {
        @Override
        public int getCount() {
            return mParser.numPages();
        }
        @Override
        public boolean isViewFromObject(View view, Object o) {
            return view == o;
        }
        @Override
        public Object instantiateItem(ViewGroup container, int position) {
            final LayoutInflater inflater = (LayoutInflater)getActivity()
                    .getSystemService(Context.LAYOUT_INFLATER_SERVICE);
            View layout = inflater.inflate(R.layout.fragment_reader_page, container, false);
            PageImageView pageImageView = (PageImageView) layout.findViewById(R.id.pageImageView);
            pageImageView.setViewMode(mPageViewMode);
            pageImageView.setOnTouchListener(ReaderFragment.this);
            container.addView(layout);
            Target t = new MyTarget(layout, position);
            loadImage(t, position);
            mTargets.put(position, t);
            return layout;
        }
        @Override
        public void destroyItem(ViewGroup container, int position, Object object) {
            View layout = (View) object;
            mPicasso.cancelRequest(mTargets.get(position));
            mTargets.delete(position);
            container.removeView(layout);
            ImageView iv = (ImageView) layout.findViewById(R.id.pageImageView);
            Drawable drawable = iv.getDrawable();
            if (drawable instanceof BitmapDrawable) {
                BitmapDrawable bd = (BitmapDrawable) drawable;
                Bitmap bm = bd.getBitmap();
                if (bm != null) {
                    bm.recycle();
                }
            }
        }
    }
    private void loadImage(Target t, int position) {
        mPicasso.load(mComicHandler.getPageUri(position))
                .memoryPolicy(MemoryPolicy.NO_STORE)
                .tag(getActivity())
                .into(t);
    }
    private class MyTarget implements Target, View.OnClickListener {
        private WeakReference<View> mLayout;
        private int mPosition;
        public MyTarget(View layout, int position) {
            mLayout = new WeakReference<>(layout);
            mPosition = position;
        }
        private void setVisibility(int imageView, int progressBar, int reloadButton) {
            View layout = mLayout.get();
            layout.findViewById(R.id.pageImageView).setVisibility(imageView);
            layout.findViewById(R.id.pageProgressBar).setVisibility(progressBar);
            layout.findViewById(R.id.reloadButton).setVisibility(reloadButton);
        }
        @Override
        public void onBitmapLoaded(Bitmap bitmap, Picasso.LoadedFrom from) {
            View layout = mLayout.get();
            if (layout == null)
                return;
            setVisibility(View.VISIBLE, View.GONE, View.GONE);
            ImageView iv = (ImageView) layout.findViewById(R.id.pageImageView);
            iv.setImageBitmap(bitmap);
        }
        @Override
        public void onBitmapFailed(Drawable errorDrawable) {
            View layout = mLayout.get();
            if (layout == null)
                return;
            setVisibility(View.GONE, View.GONE, View.VISIBLE);
            ImageButton ib = (ImageButton) layout.findViewById(R.id.reloadButton);
            ib.setOnClickListener(this);
        }
        @Override
        public void onPrepareLoad(Drawable placeHolderDrawable) {
        }
        @Override
        public void onClick(View v) {
            View layout = mLayout.get();
            if (layout == null)
                return;
            setVisibility(View.GONE, View.VISIBLE, View.GONE);
            loadImage(this, mPosition);
        }
    }
    private class MyTouchListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onSingleTapConfirmed(MotionEvent e) {
            if (!isFullscreen()) {
                setFullscreen(true, true);
                return true;
            }
            if (mIsWebtoonMode) {
                setFullscreen(false, true);
                return true;
            }
            float x = e.getX();
            int current = getCurrentPage();
            if (x < (float) mViewPager.getWidth() / 3) {
                if (current > 1) {
                    setCurrentPage(current - 1);
                } else if (hasPreviousChapter()) {
                    openPreviousChapter();
                }
            } else if (x > (float) mViewPager.getWidth() / 3 * 2) {
                if (current < mParser.numPages()) {
                    setCurrentPage(current + 1);
                } else if (hasNextChapter()) {
                    openNextChapter();
                }
            } else {
                setFullscreen(false, true);
            }
            return true;
        }
    }
    private void updatePageViews(ViewGroup parentView) {
        for (int i = 0; i < parentView.getChildCount(); i++) {
            final View child = parentView.getChildAt(i);
            if (child instanceof ViewGroup) {
                updatePageViews((ViewGroup)child);
            }
            else if (child instanceof PageImageView) {
                ((PageImageView) child).setViewMode(mPageViewMode);
            }
        }
    }
    private ActionBar getActionBar() {
        return ((AppCompatActivity)getActivity()).getSupportActionBar();
    }
    private int getStatusBarHeight() {
        int result = 0;
        int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resourceId > 0) {
            result = getResources().getDimensionPixelSize(resourceId);
        }
        return result;
    }
    private void setFullscreen(boolean fullscreen) {
        setFullscreen(fullscreen, false);
    }
    private void setFullscreen(boolean fullscreen, final boolean animated) {
        mIsFullscreen = fullscreen;

        final Toolbar toolbar = (Toolbar) getActivity().findViewById(R.id.toolbar_reader);
        View activeView = mIsWebtoonMode ? mWebtoonListView : mViewPager;
        final int duration = animated ? 220 : 0;

        if (fullscreen) {
            if (toolbar != null) {
                toolbar.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!mIsFullscreen) return;
                        int toolbarHeight = toolbar.getHeight() > 0 ? toolbar.getHeight() : 200;
                        int hideY = -toolbarHeight;

                        if (duration == 0) {
                            toolbar.setTranslationY(hideY);
                            toolbar.setVisibility(View.INVISIBLE);
                        } else {
                            toolbar.animate()
                                    .translationY(hideY)
                                    .setDuration(duration)
                                    .setInterpolator(new AccelerateInterpolator())
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (mIsFullscreen) {
                                                toolbar.setVisibility(View.INVISIBLE);
                                            }
                                        }
                                    })
                                    .start();
                        }
                    }
                });
            }

            mPageNavLayout.post(new Runnable() {
                @Override
                public void run() {
                    if (!mIsFullscreen) return;
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mPageNavLayout.getLayoutParams();
                    int navHeight = mPageNavLayout.getHeight() > 0 ? mPageNavLayout.getHeight() : 250;
                    int hideBottomY = navHeight + params.bottomMargin;

                    if (duration == 0) {
                        mPageNavLayout.setTranslationY(hideBottomY);
                        mPageNavLayout.setVisibility(View.INVISIBLE);
                    } else {
                        mPageNavLayout.animate()
                                .translationY(hideBottomY)
                                .setDuration(duration)
                                .setInterpolator(new AccelerateInterpolator())
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (mIsFullscreen) {
                                            mPageNavLayout.setVisibility(View.INVISIBLE);
                                        }
                                    }
                                })
                                .start();
                    }
                }
            });

            int flag =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_FULLSCREEN;
            if (Utils.isKitKatOrLater()) {
                flag |= View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                flag |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
                flag |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            }
            if (activeView != null) activeView.setSystemUiVisibility(flag);
        }
        else {
            if (toolbar != null) {
                toolbar.animate().cancel();
                int toolbarHeight = toolbar.getHeight() > 0 ? toolbar.getHeight() : 200;

                if (toolbar.getVisibility() != View.VISIBLE) {
                    toolbar.setTranslationY(-toolbarHeight);
                    toolbar.setVisibility(View.VISIBLE);
                }
                toolbar.animate()
                        .translationY(0f)
                        .setDuration(duration)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }

            mPageNavLayout.animate().cancel();
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mPageNavLayout.getLayoutParams();
            int navHeight = mPageNavLayout.getHeight() > 0 ? mPageNavLayout.getHeight() : 250;
            int hideBottomY = navHeight + params.bottomMargin;

            if (mPageNavLayout.getVisibility() != View.VISIBLE) {
                mPageNavLayout.setTranslationY(hideBottomY);
                mPageNavLayout.setVisibility(View.VISIBLE);
            }
            mPageNavLayout.animate()
                    .translationY(0f)
                    .setDuration(duration)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            int flag =
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (Utils.isKitKatOrLater()) {
                flag |= View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            }
            if (activeView != null) activeView.setSystemUiVisibility(flag);
        }
    }

    private boolean isFullscreen() {
        return mIsFullscreen;
    }

    private int getNavigationBarHeight() {
        Resources resources = getActivity().getResources();

        // 1. Check if the device's system config actually enables a soft navigation bar
        int showNavBarId = resources.getIdentifier("config_showNavigationBar", "bool", "android");
        boolean hasSoftNavBar = (showNavBarId > 0) && resources.getBoolean(showNavBarId);

        // 2. Fallback check: compare real screen height vs. usable display height
        if (!hasSoftNavBar && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR1) {
            android.view.Display display = getActivity().getWindowManager().getDefaultDisplay();
            android.util.DisplayMetrics realMetrics = new android.util.DisplayMetrics();
            display.getRealMetrics(realMetrics);

            android.util.DisplayMetrics displayMetrics = new android.util.DisplayMetrics();
            display.getMetrics(displayMetrics);

            hasSoftNavBar = (realMetrics.heightPixels - displayMetrics.heightPixels) > 0
                    || (realMetrics.widthPixels - displayMetrics.widthPixels) > 0;
        }

        if (!hasSoftNavBar) {
            return 0;
        }

        int resourceId = resources.getIdentifier("navigation_bar_height", "dimen", "android");
        return (resourceId > 0) ? resources.getDimensionPixelSize(resourceId) : 0;
    }

}
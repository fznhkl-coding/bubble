package com.nkanaev.comics.fragment;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Environment;
import android.support.v4.app.Fragment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.nkanaev.comics.R;
import com.nkanaev.comics.activity.ReaderActivity;
import com.nkanaev.comics.managers.Utils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


public class BrowserFragment extends Fragment
        implements AdapterView.OnItemClickListener {
    private final static String STATE_CURRENT_DIR = "stateCurrentDir";
    private final static String STATE_SHOWING_ROOTS = "stateShowingRoots";

    private ListView mListView;
    private File mCurrentDir;
    private File mCurrentRoot;
    private List<File> mStorageRoots;
    private boolean mShowingStorageRoots = false;
    private File[] mSubdirs = new File[]{};
    private TextView mDirTextView;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mStorageRoots = Utils.getStorageRoots(getActivity());
        mCurrentRoot = mStorageRoots.get(0);

        if (savedInstanceState != null) {
            mShowingStorageRoots = savedInstanceState.getBoolean(STATE_SHOWING_ROOTS, false);
            mCurrentDir = (File) savedInstanceState.getSerializable(STATE_CURRENT_DIR);
            if (mCurrentDir != null) {
                for (File root : mStorageRoots) {
                    if (mCurrentDir.getAbsolutePath().startsWith(root.getAbsolutePath())) {
                        mCurrentRoot = root;
                        break;
                    }
                }
            }
        } else {
            mCurrentDir = mCurrentRoot;
        }

        getActivity().setTitle(R.string.menu_browser);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final View view = inflater.inflate(R.layout.fragment_browser, container, false);

        ViewGroup toolbar = (ViewGroup) getActivity().findViewById(R.id.toolbar);
        ViewGroup breadcrumbLayout = (ViewGroup) inflater.inflate(R.layout.breadcrumb, toolbar, false);
        toolbar.addView(breadcrumbLayout);
        mDirTextView = (TextView) breadcrumbLayout.findViewById(R.id.dir_textview);

        if (mShowingStorageRoots) {
            showStorageRoots();
        } else {
            setCurrentDir(mCurrentDir);
        }

        mListView = (ListView) view.findViewById(R.id.listview_browser);
        mListView.setAdapter(new DirectoryAdapter());
        mListView.setOnItemClickListener(this);

        return view;
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        outState.putSerializable(STATE_CURRENT_DIR, mCurrentDir);
        outState.putBoolean(STATE_SHOWING_ROOTS, mShowingStorageRoots);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        ViewGroup toolbar = (ViewGroup) getActivity().findViewById(R.id.toolbar);
        ViewGroup breadcrumb = (ViewGroup) toolbar.findViewById(R.id.breadcrumb_layout);
        toolbar.removeView(breadcrumb);
        super.onDestroyView();
    }

    private void showStorageRoots() {
        mShowingStorageRoots = true;
        mCurrentDir = null;
        mSubdirs = mStorageRoots.toArray(new File[mStorageRoots.size()]);

        if (mListView != null) {
            mListView.invalidateViews();
        }
        mDirTextView.setText("Storage");
    }

    private void setCurrentDir(File dir) {
        if (dir == null || !dir.canRead()) {
            return;
        }

        mShowingStorageRoots = false;
        mCurrentDir = dir;

        for (File root : mStorageRoots) {
            if (mCurrentDir.getAbsolutePath().startsWith(root.getAbsolutePath())) {
                mCurrentRoot = root;
                break;
            }
        }

        ArrayList<File> subdirs = new ArrayList<>();
        File[] files = mCurrentDir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isHidden() && (f.isDirectory() || Utils.isArchive(f.getName()))) {
                    subdirs.add(f);
                }
            }
        }
        Collections.sort(subdirs);

        // Add parent/up navigation at index 0 after sorting
        File parent = isAtStorageRoot(mCurrentDir) ? new File("..") : mCurrentDir.getParentFile();
        if (parent != null) {
            subdirs.add(0, parent);
        }

        mSubdirs = subdirs.toArray(new File[subdirs.size()]);

        if (mListView != null) {
            mListView.invalidateViews();
        }

        String relPath = mCurrentRoot.toURI().relativize(mCurrentDir.toURI()).getPath();
        mDirTextView.setText("/" + relPath);
    }

    private boolean isAtStorageRoot(File dir) {
        for (File root : mStorageRoots) {
            if (dir.getAbsolutePath().equals(root.getAbsolutePath())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        File file = mSubdirs[position];
        if (!mShowingStorageRoots && position == 0 && isAtStorageRoot(mCurrentDir)) {
            showStorageRoots();
        } else if (mShowingStorageRoots || file.isDirectory()) {
            setCurrentDir(file);
        } else {
            Intent intent = new Intent(getActivity(), ReaderActivity.class);
            intent.putExtra(ReaderFragment.PARAM_HANDLER, file);
            intent.putExtra(ReaderFragment.PARAM_MODE, ReaderFragment.Mode.MODE_BROWSER);
            startActivity(intent);
        }
    }

    private void setIcon(View convertView, File file, boolean isDirectory) {
        ImageView view = (ImageView) convertView.findViewById(R.id.directory_row_icon);
        int colorRes = R.color.circle_grey;
        if (isDirectory) {
            view.setImageResource(R.drawable.ic_folder_white_24dp);
        } else {
            view.setImageResource(R.drawable.ic_file_document_box_white_24dp);

            String name = file.getName();
            if (Utils.isZip(name)) {
                colorRes = R.color.circle_green;
            } else if (Utils.isRar(name)) {
                colorRes = R.color.circle_red;
            }
        }

        GradientDrawable shape = (GradientDrawable) view.getBackground();
        shape.setColor(getResources().getColor(colorRes));
    }

    private final class DirectoryAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return mSubdirs.length;
        }

        @Override
        public long getItemId(int position) {
            return 0;
        }

        @Override
        public Object getItem(int position) {
            return mSubdirs[position];
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = getActivity().getLayoutInflater().inflate(R.layout.row_directory, parent, false);
            }

            File file = mSubdirs[position];
            TextView textView = (TextView) convertView.findViewById(R.id.directory_row_text);

            if (mShowingStorageRoots) {
                String internalPath = Environment.getExternalStorageDirectory().getAbsolutePath();
                try {
                    internalPath = Environment.getExternalStorageDirectory().getCanonicalPath();
                } catch (IOException ignored) {}

                if (file.getAbsolutePath().equals(internalPath)) {
                    textView.setText("Internal Storage");
                } else {
                    textView.setText("External Storage (" + file.getName() + ")");
                }
                setIcon(convertView, file, true);
            } else if (position == 0) {
                textView.setText("..");
                setIcon(convertView, file, true);
            } else {
                textView.setText(file.getName());
                setIcon(convertView, file, file.isDirectory());
            }

            return convertView;
        }
    }
}
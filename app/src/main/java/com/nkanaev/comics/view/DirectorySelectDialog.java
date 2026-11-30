package com.nkanaev.comics.view;

import android.app.Dialog;
import android.content.Context;
import android.os.Environment;
import android.support.v4.content.ContextCompat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.nkanaev.comics.R;

import java.io.File;
import java.io.FileFilter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;


public class DirectorySelectDialog
        extends Dialog
        implements View.OnClickListener, AdapterView.OnItemClickListener {
    private Button mSetButton;
    private Button mCancelButton;
    private OnDirectorySelectListener mListener;
    private ListView mListView;
    private TextView mTitleTextView;
    private File mCurrentDir;
    private File[] mSubdirs;
    private FileFilter mDirectoryFilter;

    private DirectoryListAdapter mAdapter;
    private List<File> mStorageRoots;
    private boolean mShowingStorageRoots = false;

    public interface OnDirectorySelectListener {
        public void onDirectorySelect(File file);
    }

    public DirectorySelectDialog(Context context) {
        super(context, R.style.MyDialogStyle);
        setContentView(R.layout.dialog_directorypicker);
        mSetButton = (Button) findViewById(R.id.directory_picker_confirm);
        mCancelButton = (Button) findViewById(R.id.directory_picker_cancel);
        mListView = (ListView) findViewById(R.id.directory_listview);
        mTitleTextView = (TextView) findViewById(R.id.directory_current_text);

        mSetButton.setOnClickListener(this);
        mCancelButton.setOnClickListener(this);

        mStorageRoots = getStorageRoots();
        mAdapter = new DirectoryListAdapter();
        mListView.setAdapter(mAdapter);
        mListView.setOnItemClickListener(this);

        mDirectoryFilter = new FileFilter() {
            public boolean accept(File file) {
                return file.isDirectory() && !file.isHidden();
            }
        };
    }

    private List<File> getStorageRoots() {
        List<File> roots = new ArrayList<>();
        File[] externalFilesDirs = ContextCompat.getExternalFilesDirs(getContext(), null);

        if (externalFilesDirs != null) {
            for (File dir : externalFilesDirs) {
                if (dir != null) {
                    String path = dir.getAbsolutePath();
                    int androidDataIndex = path.indexOf("/Android/data/");
                    if (androidDataIndex != -1) {
                        File root = new File(path.substring(0, androidDataIndex));
                        if (root.exists() && root.canRead() && !roots.contains(root)) {
                            roots.add(root);
                        }
                    }
                }
            }
        }

        if (roots.isEmpty()) {
            roots.add(Environment.getExternalStorageDirectory());
        }

        // Fallback for Android 4.3 and below (e.g., Samsung Galaxy Grand Quattro on Android 4.1)
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.KITKAT) {
            String[] legacyPaths = {
                    "/storage/extSdCard",
                    "/mnt/extSdCard",
                    "/storage/sdcard1",
                    "/mnt/sdcard/external_sd",
                    "/storage/external_SD"
            };

            for (String path : legacyPaths) {
                File sdCard = new File(path);
                if (sdCard.exists() && sdCard.isDirectory() && sdCard.canRead() && !roots.contains(sdCard)) {
                    // Ensure it is not empty/unmounted and not a symlink to internal storage
                    File[] contents = sdCard.listFiles();
                    if (contents != null && contents.length > 0) {
                        roots.add(sdCard);
                    }
                }
            }
        }

        return roots;
    }

    public void showStorageRoots() {
        mShowingStorageRoots = true;
        mCurrentDir = null;
        mSubdirs = mStorageRoots.toArray(new File[mStorageRoots.size()]);
        mTitleTextView.setText("Select Storage");
        mSetButton.setEnabled(false);
        mAdapter.notifyDataSetChanged();
    }

    public void setCurrentDirectory(File path) {
        if (path == null || !path.canRead()) {
            return;
        }

        mShowingStorageRoots = false;
        mCurrentDir = path;
        mSetButton.setEnabled(true);

        File[] files = mCurrentDir.listFiles(mDirectoryFilter);
        ArrayList<File> subDirs = new ArrayList<>();
        if (files != null) {
            subDirs.addAll(Arrays.asList(files));
            Collections.sort(subDirs);
        }

        File parent = mStorageRoots.contains(mCurrentDir) ? new File("..") : mCurrentDir.getParentFile();
        if (parent != null) {
            subDirs.add(0, parent);
        }

        mSubdirs = subDirs.toArray(new File[subDirs.size()]);
        mTitleTextView.setText(mCurrentDir.getPath());
        mAdapter.notifyDataSetChanged();
    }

    public void setOnDirectorySelectListener(OnDirectorySelectListener l) {
        mListener = l;
    }

    @Override
    public void onClick(View v) {
        if (v == mSetButton && mCurrentDir != null) {
            if (mListener != null) {
                mListener.onDirectorySelect(mCurrentDir);
            }
        }
        dismiss();
    }

    @Override
    public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        File selected = mSubdirs[position];
        if (!mShowingStorageRoots && position == 0 && mStorageRoots.contains(mCurrentDir)) {
            showStorageRoots();
        } else {
            setCurrentDirectory(selected);
        }
    }

    private class DirectoryListAdapter extends BaseAdapter {
        @Override
        public Object getItem(int position) {
            return mSubdirs[position];
        }

        @Override
        public long getItemId(int position) {
            return 0;
        }

        @Override
        public int getCount() {
            return (mSubdirs != null) ? mSubdirs.length : 0;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(getContext())
                        .inflate(R.layout.row_directory, parent, false);
            }

            File dir = mSubdirs[position];
            TextView textView = (TextView) convertView.findViewById(R.id.directory_row_text);

            if (mShowingStorageRoots) {
                if (dir.equals(Environment.getExternalStorageDirectory())) {
                    textView.setText("Internal Storage");
                } else {
                    textView.setText("External Storage (" + dir.getName() + ")");
                }
            } else if (position == 0) {
                textView.setText("..");
            } else {
                textView.setText(dir.getName());
            }

            return convertView;
        }
    }
}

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
import com.nkanaev.comics.managers.Utils;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileFilter;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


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

        mStorageRoots = Utils.getStorageRoots(getContext());;
        mAdapter = new DirectoryListAdapter();
        mListView.setAdapter(mAdapter);
        mListView.setOnItemClickListener(this);

        mDirectoryFilter = new FileFilter() {
            public boolean accept(File file) {
                return file.isDirectory() && !file.isHidden();
            }
        };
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
                String internalPath = Environment.getExternalStorageDirectory().getAbsolutePath();
                try {
                    internalPath = Environment.getExternalStorageDirectory().getCanonicalPath();
                } catch (IOException ignored) {}

                if (dir.getAbsolutePath().equals(internalPath)) {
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

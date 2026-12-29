package my.fznhkl.bubblz.managers;

import java.io.File;
import java.util.*;

import android.content.Context;
import android.os.AsyncTask;

import my.fznhkl.bubblz.model.Comic;
import my.fznhkl.bubblz.model.Storage;
import my.fznhkl.bubblz.parsers.Parser;
import my.fznhkl.bubblz.parsers.ParserFactory;

public class Scanner extends AsyncTask<Void, Void, Void> {
    private Storage mStorage;
    private Context mContext;
    private DirectoryIterator mDirIterator;

    public Scanner(Context context, Storage storage, File rootDir) {
        mContext = context;
        mStorage = storage;
        mDirIterator = new DirectoryIterator(rootDir);
    }

    private boolean isSeriesFolderWithCoverOnly(File dir) {
        if (!dir.isDirectory()) return false;
        File[] children = dir.listFiles();
        if (children == null) return true;

        int imageCount = 0;
        boolean hasArchiveOrSubdir = false;

        for (File child : children) {
            String name = child.getName().toLowerCase();
            if (child.isDirectory() || Utils.isArchive(name)) {
                hasArchiveOrSubdir = true;
            } else if (Utils.isImage(name)) {
                // Ignore custom folder cover files
                if (!name.matches("^(cover|folder)\\.(jpg|jpeg|png|webp)$")) {
                    imageCount++;
                }
            }
        }
        // Skip treating this folder as a comic book if it holds archives/subfolders or has no comic pages
        return hasArchiveOrSubdir || imageCount == 0;
    }

    @Override
    protected Void doInBackground(Void... params) {
        ArrayList<Comic> allComics = mStorage.listComics();
        HashMap<File, Comic> dirComics = new HashMap<>();
        for (Comic c : allComics) {
            dirComics.put(c.getFile(), c);
        }

        for (File file : mDirIterator) {
            if (isCancelled()) return null;

            // Do not index series folders that only contain archives + cover.png
            if (file.isDirectory() && isSeriesFolderWithCoverOnly(file)) {
                continue;
            }

            if (dirComics.containsKey(file)) {
                dirComics.remove(file);
                continue;
            }

            Parser parser = ParserFactory.create(file);
            if (parser == null) continue;
            if (parser.numPages() > 0) {
                mStorage.addBook(file, parser.getType(), parser.numPages());
            }
        }

        for (Comic missing : dirComics.values()) {
            File coverCache = Utils.getCacheFile(mContext, missing.getFile().getAbsolutePath());
            coverCache.delete();
            mStorage.removeComic(missing.getId());
        }

        return null;
    }

    private class DirectoryIterator implements Iterable<File>, Iterator<File> {
        Deque<File> mFiles = new ArrayDeque<>();

        public DirectoryIterator(File root) {
            mFiles.push(root);
        }

        @Override
        public Iterator<File> iterator() {
            return this;
        }

        @Override
        public boolean hasNext() {
            return !mFiles.isEmpty();
        }

        @Override
        public File next() {
            File f = mFiles.pop();
            if (f.isDirectory()) {
                File[] children = f.listFiles();
                if (children != null) {
                    mFiles.addAll(Arrays.asList(children));
                }
            }
            return f;
        }

        @Override
        public void remove() {

        }
    }
}

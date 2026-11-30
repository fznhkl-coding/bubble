package com.nkanaev.comics.managers;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;

import com.nkanaev.comics.Constants;
import com.nkanaev.comics.parsers.Parser;
import com.nkanaev.comics.parsers.ParserFactory;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Request;
import com.squareup.picasso.RequestHandler;

import com.nkanaev.comics.model.Comic;


public class LocalCoverHandler extends RequestHandler {

    private final static String HANDLER_URI = "localcover";
    private final static String[] CUSTOM_COVER_NAMES = {
            "cover.jpg", "cover.jpeg", "cover.png", "folder.jpg", "folder.png"
    };
    private Context mContext;

    public LocalCoverHandler(Context context) {
        mContext = context;
    }

    @Override
    public boolean canHandleRequest(Request data) {
        return HANDLER_URI.equals(data.uri.getScheme());
    }

    @Override
    public Result load(Request data, int networkPolicy) throws IOException {
        boolean isFolderCover = "folder".equals(data.uri.getQueryParameter("type"));

        // 1. If loading a folder cover, check for an explicit cover.jpg / cover.png first
        if (isFolderCover) {
            File comicFile = new File(data.uri.getPath());
            File parentDir = comicFile.getParentFile();
            if (parentDir != null && parentDir.isDirectory()) {
                for (String name : CUSTOM_COVER_NAMES) {
                    File customCover = new File(parentDir, name);
                    if (customCover.isFile()) {
                        BitmapFactory.Options opts = decodeSampledOptions(customCover);
                        return new Result(BitmapFactory.decodeFile(customCover.getAbsolutePath(), opts), Picasso.LoadedFrom.DISK);
                    }
                }
            }
        }

        // 2. Otherwise extract & cache from the comic archive (skipping blank pages for folders)
        String path = getCoverPath(data.uri, isFolderCover);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return new Result(BitmapFactory.decodeFile(path, options), Picasso.LoadedFrom.DISK);
    }

    private BitmapFactory.Options decodeSampledOptions(File imageFile) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(imageFile.getAbsolutePath(), options);
        options.inSampleSize = Utils.calculateInSampleSize(options,
                Constants.COVER_THUMBNAIL_WIDTH, Constants.COVER_THUMBNAIL_HEIGHT);
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return options;
    }

    private String getCoverPath(Uri comicUri, boolean skipBlankPages) throws IOException {
        String cacheKey = comicUri.getPath() + (skipBlankPages ? "_folder_v2" : "");
        File coverFile = Utils.getCacheFile(mContext, cacheKey);

        if (!coverFile.isFile()) {
            Parser parser = ParserFactory.create(comicUri.getPath());
            int maxPagesToCheck = skipBlankPages ? Math.min(5, parser.numPages()) : 1;
            Bitmap chosenBitmap = null;

            for (int page = 0; page < maxPagesToCheck; page++) {
                Bitmap candidate = decodePageThumbnail(parser, page);
                if (candidate != null) {
                    if (chosenBitmap == null) {
                        chosenBitmap = candidate;
                    }
                    if (!skipBlankPages || !isMostlyBlank(candidate)) {
                        if (chosenBitmap != candidate) {
                            chosenBitmap.recycle();
                        }
                        chosenBitmap = candidate;
                        break;
                    } else if (chosenBitmap != candidate) {
                        candidate.recycle();
                    }
                }
            }

            if (chosenBitmap != null) {
                FileOutputStream outputStream = new FileOutputStream(coverFile);
                chosenBitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream);
                outputStream.close();
                chosenBitmap.recycle();
            }
        }

        return coverFile.getAbsolutePath();
    }

    private Bitmap decodePageThumbnail(Parser parser, int pageIndex) throws IOException {
        InputStream stream = parser.getPage(pageIndex);
        if (stream == null) return null;

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeStream(stream, null, options);
        options.inSampleSize = Utils.calculateInSampleSize(options,
                Constants.COVER_THUMBNAIL_WIDTH, Constants.COVER_THUMBNAIL_HEIGHT);
        options.inJustDecodeBounds = false;
        stream.close();

        stream = parser.getPage(pageIndex);
        Bitmap result = BitmapFactory.decodeStream(stream, null, options);
        stream.close();
        return result;
    }

    private boolean isMostlyBlank(Bitmap bmp) {
        int width = bmp.getWidth();
        int height = bmp.getHeight();
        if (width <= 0 || height <= 0) return true;

        int stepX = Math.max(1, width / 10);
        int stepY = Math.max(1, height / 10);
        int nonWhitePixels = 0;
        int totalSampled = 0;

        for (int x = 0; x < width; x += stepX) {
            for (int y = 0; y < height; y += stepY) {
                int pixel = bmp.getPixel(x, y);
                int r = Color.red(pixel);
                int g = Color.green(pixel);
                int b = Color.blue(pixel);
                totalSampled++;
                // Check if pixel is significantly darker than pure white (245)
                if (r < 245 || g < 245 || b < 245) {
                    nonWhitePixels++;
                }
            }
        }
        // Consider blank if less than 5% of sampled pixels have actual artwork
        return totalSampled > 0 && ((float) nonWhitePixels / totalSampled) < 0.05f;
    }

    public static Uri getComicCoverUri(Comic comic) {
        return new Uri.Builder()
                .scheme(HANDLER_URI)
                .path(comic.getFile().getAbsolutePath())
                .fragment(comic.getType())
                .build();
    }

    public static Uri getFolderCoverUri(Comic comic) {
        return new Uri.Builder()
                .scheme(HANDLER_URI)
                .path(comic.getFile().getAbsolutePath())
                .appendQueryParameter("type", "folder")
                .fragment(comic.getType())
                .build();
    }
}
package com.nkanaev.comics.activity;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.MenuItem;
import android.content.res.Configuration;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.view.GravityCompat;
import android.support.v4.widget.DrawerLayout;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.app.ActionBarDrawerToggle;
import android.support.v7.widget.Toolbar;
import android.support.design.widget.NavigationView;
import android.support.design.widget.NavigationView.OnNavigationItemSelectedListener;
import android.view.View;
import android.widget.Toast;

import com.mikepenz.aboutlibraries.Libs;
import com.mikepenz.aboutlibraries.LibsConfiguration;
import com.squareup.picasso.Picasso;
import com.mikepenz.aboutlibraries.LibsBuilder;
import com.mikepenz.aboutlibraries.entity.Library;
import com.mikepenz.aboutlibraries.ui.LibsFragment;

import com.nkanaev.comics.fragment.BrowserFragment;
import com.nkanaev.comics.fragment.LibraryFragment;
import com.nkanaev.comics.R;
import com.nkanaev.comics.managers.LocalCoverHandler;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;


public class MainActivity extends AppCompatActivity {
    private final static String CURRENT_MENU_ITEM = "STATE::CURRENT_NAV_ITEM";
    private static final int REQUEST_STORAGE_PERMISSION = 1001;

    private DrawerLayout mDrawerLayout;
    private ActionBarDrawerToggle mDrawerToggle;
    private int mCurrentNavItem;
    private Picasso mPicasso;

    private LibsFragment mAboutFragment;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.layout_main);

        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setHomeButtonEnabled(true);
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        mPicasso = new Picasso.Builder(this)
                .addRequestHandler(new LocalCoverHandler(this))
                .build();

        NavigationView navigationView = (NavigationView) findViewById(R.id.navigation_view);
        setupNavigationView(navigationView);

        mDrawerLayout = (DrawerLayout) findViewById(R.id.drawer_layout);
        mDrawerToggle = new ActionBarDrawerToggle(
                this, mDrawerLayout,
                R.string.drawer_open, R.string.drawer_close);
        mDrawerLayout.setDrawerListener(mDrawerToggle);

        if (savedInstanceState == null) {
            setFragment(new LibraryFragment());
            mCurrentNavItem = R.id.drawer_menu_library;
            navigationView.getMenu().findItem(mCurrentNavItem).setChecked(true);
            checkStoragePermissions();
        }
        else {
            FragmentManager fragmentManager = getSupportFragmentManager();
            if (fragmentManager.getBackStackEntryCount() > 0) {
                mDrawerToggle.setDrawerIndicatorEnabled(false);
            }
            mCurrentNavItem = savedInstanceState.getInt(CURRENT_MENU_ITEM);

            navigationView.getMenu().findItem(mCurrentNavItem).setChecked(true);
        }
    }

    private void checkStoragePermissions() {
        if (Build.VERSION.SDK_INT >= 30) { // Android 11+ (All Files Access)
            try {
                Method isManager = Environment.class.getMethod("isExternalStorageManager");
                boolean granted = (Boolean) isManager.invoke(null);
                if (!granted) {
                    try {
                        Intent intent = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION");
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, REQUEST_STORAGE_PERMISSION);
                    } catch (Exception e) {
                        Intent intent = new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION");
                        startActivityForResult(intent, REQUEST_STORAGE_PERMISSION);
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else if (Build.VERSION.SDK_INT >= 23) { // Android 6.0 - 10
            try {
                String permission = "android.permission.READ_EXTERNAL_STORAGE";
                Method checkPerm = getClass().getMethod("checkSelfPermission", String.class);
                int status = (Integer) checkPerm.invoke(this, permission);
                if (status != PackageManager.PERMISSION_GRANTED) {
                    Method reqPerm = getClass().getMethod("requestPermissions", String[].class, int.class);
                    reqPerm.invoke(this, new Object[]{new String[]{permission}, REQUEST_STORAGE_PERMISSION});
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_STORAGE_PERMISSION && Build.VERSION.SDK_INT >= 30) {
            try {
                Method isManager = Environment.class.getMethod("isExternalStorageManager");
                boolean granted = (Boolean) isManager.invoke(null);
                if (granted) {
                    recreate();
                } else {
                    Toast.makeText(this, "All files access is needed to read .cbz/.cbr comics.", Toast.LENGTH_LONG).show();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == REQUEST_STORAGE_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                recreate();
            } else {
                Toast.makeText(this, "Storage permission is required to read comics.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        mDrawerToggle.syncState();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(CURRENT_MENU_ITEM, mCurrentNavItem);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        mDrawerToggle.onConfigurationChanged(newConfig);
    }

    public Picasso getPicasso() {
        return mPicasso;
    }

    private void setFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content_frame, fragment)
                .commit();
    }

    public void pushFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content_frame, fragment)
                .addToBackStack(null)
                .commit();

        mDrawerToggle.setDrawerIndicatorEnabled(false);
    }

    private boolean popFragment() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        if (fragmentManager.getBackStackEntryCount() > 0) {
            if (fragmentManager.getBackStackEntryCount() == 1) {
                mDrawerToggle.setDrawerIndicatorEnabled(true);
            }

            fragmentManager.popBackStack();
            return true;
        }
        return false;
    }

    private void setupNavigationView(NavigationView view) {
        view.setNavigationItemSelectedListener(new OnNavigationItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(final MenuItem menuItem) {
                if (mCurrentNavItem == menuItem.getItemId()) {
                    mDrawerLayout.closeDrawers();
                    return true;
                }

                mCurrentNavItem = menuItem.getItemId();
                menuItem.setChecked(true);
                mDrawerLayout.closeDrawers();

                switch (menuItem.getItemId()) {
                    case R.id.drawer_menu_library:
                        setFragment(new LibraryFragment());
                        break;
                    case R.id.drawer_menu_browser:
                        setFragment(new BrowserFragment());
                        break;
                    case R.id.drawer_menu_about:
                        setTitle(R.string.menu_about);
                        if (mAboutFragment != null) {
                            setFragment(mAboutFragment);
                        } else {
                            mDrawerLayout.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    setFragment(createAboutFragment());
                                }
                            }, 200);
                        }
                        break;
                }

                return true;
            }
        });
    }

    private LibsFragment createAboutFragment() {
        if (mAboutFragment != null) {
            return mAboutFragment;
        }

        final List<String> libraryOrder = Arrays.asList("Picasso", "Junrar", "AboutLibraries");

        mAboutFragment = new LibsBuilder()
                .withAboutIconShown(true)
                .withAboutAppName(getString(R.string.app_name))
                .withAboutDescription(getString(R.string.app_description))
                .withAboutVersionShown(true)
                .withAnimations(false)
                .withAutoDetect(false)
                .withLicenseShown(true)
                .withFields(R.string.class.getFields())
                .withLibraries("Picasso", "Junrar", "AboutLibraries")
                .withLibraryComparator(new Comparator<Library>() {
                    @Override
                    public int compare(Library l1, Library l2) {
                        Integer i1 = libraryOrder.indexOf(l1.getDefinedName());
                        Integer i2 = libraryOrder.indexOf(l2.getDefinedName());
                        return i1.compareTo(i2);
                    }
                })
                .fragment();

        return mAboutFragment;
    }
    @Override
    public void onBackPressed() {
        if (!popFragment()) {
            finish();
        }
    }
    @Override
    public boolean onSupportNavigateUp() {
        if (!popFragment()) {
            if (mDrawerLayout.isDrawerOpen(GravityCompat.START))
                mDrawerLayout.closeDrawers();
            else
                mDrawerLayout.openDrawer(GravityCompat.START);
        }
        return super.onSupportNavigateUp();
    }
}
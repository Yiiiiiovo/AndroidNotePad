/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import android.app.AlertDialog;
import android.app.ListActivity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.ContextMenu;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.CursorAdapter;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays a list of notes. Supports searching by title/content, filtering by
 * category, theme switching and exporting/backing up notes.
 */
public class NotesList extends ListActivity {

    private static final String TAG = "NotesList";

    private static final String PREFS_NAME = "notepad_prefs";
    private static final String PREF_THEME = "theme";
    private static final String BACKUP_FILE = "notepad_backup.json";
    private static final int REQUEST_EXPORT = 1;

    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID,                        // 0
            NotePad.Notes.COLUMN_NAME_TITLE,          // 1
            NotePad.Notes.COLUMN_NAME_NOTE,           // 2
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, // 3
            NotePad.Notes.COLUMN_NAME_CREATE_DATE,    // 4
            NotePad.Notes.COLUMN_NAME_CATEGORY        // 5
    };

    private static final int COLUMN_INDEX_TITLE = 1;
    private static final int COLUMN_INDEX_NOTE = 2;
    private static final int COLUMN_INDEX_MODIFIED = 3;
    private static final int COLUMN_INDEX_CREATE = 4;
    private static final int COLUMN_INDEX_CATEGORY = 5;

    private NoteAdapter mAdapter;
    private String mQuery = "";
    private String mCategory = "全部";
    private String mExportContent = "";
    private final SimpleDateFormat mDateFormat =
            new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyTheme();
        super.onCreate(savedInstanceState);

        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        setContentView(R.layout.notes_list);
        getListView().setOnCreateContextMenuListener(this);

        mAdapter = new NoteAdapter(this, null);
        setListAdapter(mAdapter);
        getListView().setEmptyView(findViewById(R.id.empty));

        requery();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mAdapter != null) {
            requery();
        }
    }

    private void applyTheme() {
        int theme = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_THEME, 0);
        if (theme == 1) {
            setTheme(R.style.AppTheme_Green);
        } else if (theme == 2) {
            setTheme(R.style.AppTheme_Purple);
        }
    }

    private void requery() {
        List<String> args = new ArrayList<String>();
        StringBuilder selection = new StringBuilder();

        if (mQuery.length() > 0) {
            selection.append("(")
                    .append(NotePad.Notes.COLUMN_NAME_TITLE).append(" LIKE ? OR ")
                    .append(NotePad.Notes.COLUMN_NAME_NOTE).append(" LIKE ?)");
            args.add("%" + mQuery + "%");
            args.add("%" + mQuery + "%");
        }

        if (!"全部".equals(mCategory)) {
            if (selection.length() > 0) {
                selection.append(" AND ");
            }
            selection.append(NotePad.Notes.COLUMN_NAME_CATEGORY).append("=?");
            args.add(mCategory);
        }

        Cursor cursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                PROJECTION,
                selection.length() > 0 ? selection.toString() : null,
                args.isEmpty() ? null : args.toArray(new String[0]),
                NotePad.Notes.DEFAULT_SORT_ORDER);

        mAdapter.changeCursor(cursor);
        updateSubtitle();
    }

    private void updateSubtitle() {
        if (getActionBar() != null) {
            getActionBar().setSubtitle(mCategory + " · " + mAdapter.getCount() + " 条");
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        MenuItem searchItem = menu.findItem(R.id.menu_search);
        SearchView searchView = (SearchView) searchItem.getActionView();
        if (searchView != null) {
            searchView.setQueryHint(getString(R.string.search_hint));
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override
                public boolean onQueryTextSubmit(String query) {
                    return true;
                }

                @Override
                public boolean onQueryTextChange(String newText) {
                    mQuery = newText == null ? "" : newText.trim();
                    if (mAdapter != null) {
                        requery();
                    }
                    return true;
                }
            });
        }

        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        MenuItem pasteItem = menu.findItem(R.id.menu_paste);
        if (pasteItem != null) {
            pasteItem.setEnabled(clipboard.hasPrimaryClip());
        }

        if (getListAdapter() != null && getListAdapter().getCount() > 0) {
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());
            Intent intent = new Intent(Intent.ACTION_EDIT, uri);
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
            menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, Menu.NONE, Menu.NONE,
                    new ComponentName(this, NotesList.class), null, intent, Menu.NONE, null);
        } else {
            menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_add) {
            startActivity(new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI));
            return true;
        } else if (id == R.id.menu_paste) {
            startActivity(new Intent(Intent.ACTION_PASTE, NotePad.Notes.CONTENT_URI));
            return true;
        } else if (id == R.id.menu_category) {
            showCategoryDialog();
            return true;
        } else if (id == R.id.menu_theme) {
            showThemeDialog();
            return true;
        } else if (id == R.id.menu_export) {
            exportNotes();
            return true;
        } else if (id == R.id.menu_backup) {
            backupNotes();
            return true;
        } else if (id == R.id.menu_restore) {
            confirmRestore();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showCategoryDialog() {
        final String[] categories = getResources().getStringArray(R.array.categories_filter);
        int checked = 0;
        for (int i = 0; i < categories.length; i++) {
            if (categories[i].equals(mCategory)) {
                checked = i;
                break;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_category)
                .setSingleChoiceItems(categories, checked,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                mCategory = categories[which];
                                dialog.dismiss();
                                requery();
                            }
                        })
                .show();
    }

    private void showThemeDialog() {
        final String[] themes = getResources().getStringArray(R.array.theme_names);
        int checked = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_THEME, 0);

        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_theme)
                .setSingleChoiceItems(themes, checked,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                        .edit().putInt(PREF_THEME, which).apply();
                                dialog.dismiss();
                                recreate();
                            }
                        })
                .show();
    }

    private void exportNotes() {
        StringBuilder sb = new StringBuilder();
        Cursor cursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI, PROJECTION, null, null,
                NotePad.Notes.DEFAULT_SORT_ORDER);

        if (cursor != null) {
            while (cursor.moveToNext()) {
                sb.append("标题：").append(cursor.getString(COLUMN_INDEX_TITLE)).append("\n");
                sb.append("分类：").append(cursor.getString(COLUMN_INDEX_CATEGORY)).append("\n");
                sb.append("更新时间：")
                        .append(mDateFormat.format(new Date(cursor.getLong(COLUMN_INDEX_MODIFIED))))
                        .append("\n");
                sb.append(cursor.getString(COLUMN_INDEX_NOTE)).append("\n");
                sb.append("\n----------------------------------------\n\n");
            }
            cursor.close();
        }

        if (sb.length() == 0) {
            Toast.makeText(this, R.string.no_notes, Toast.LENGTH_SHORT).show();
            return;
        }

        mExportContent = sb.toString();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "NotePad_"
                + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(new Date())
                + ".txt");
        startActivityForResult(intent, REQUEST_EXPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EXPORT && resultCode == RESULT_OK && data != null) {
            OutputStream out = null;
            try {
                out = getContentResolver().openOutputStream(data.getData());
                if (out != null) {
                    out.write(mExportContent.getBytes("UTF-8"));
                    Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Log.e(TAG, "export failed", e);
                Toast.makeText(this, R.string.export_failed, Toast.LENGTH_SHORT).show();
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    private void backupNotes() {
        Cursor cursor = getContentResolver().query(
                NotePad.Notes.CONTENT_URI, PROJECTION, null, null,
                NotePad.Notes.DEFAULT_SORT_ORDER);

        JSONArray array = new JSONArray();
        if (cursor != null) {
            while (cursor.moveToNext()) {
                try {
                    JSONObject note = new JSONObject();
                    note.put("title", cursor.getString(COLUMN_INDEX_TITLE));
                    note.put("note", cursor.getString(COLUMN_INDEX_NOTE));
                    note.put("created", cursor.getLong(COLUMN_INDEX_CREATE));
                    note.put("modified", cursor.getLong(COLUMN_INDEX_MODIFIED));
                    note.put("category", cursor.getString(COLUMN_INDEX_CATEGORY));
                    array.put(note);
                } catch (Exception e) {
                    Log.e(TAG, "backup item failed", e);
                }
            }
            cursor.close();
        }

        File file = new File(getFilesDir(), BACKUP_FILE);
        try {
            OutputStreamWriter writer = new OutputStreamWriter(
                    new FileOutputStream(file), "UTF-8");
            writer.write(array.toString());
            writer.close();
            Toast.makeText(this, getString(R.string.backup_success, file.getAbsolutePath()),
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "backup failed", e);
            Toast.makeText(this, R.string.backup_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmRestore() {
        final File file = new File(getFilesDir(), BACKUP_FILE);
        if (!file.exists()) {
            Toast.makeText(this, R.string.restore_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setMessage(R.string.restore_confirm)
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.button_ok,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                restoreNotes(file);
                            }
                        })
                .show();
    }

    private void restoreNotes(File file) {
        try {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            JSONArray array = new JSONArray(sb.toString());
            getContentResolver().delete(NotePad.Notes.CONTENT_URI, null, null);

            for (int i = 0; i < array.length(); i++) {
                JSONObject note = array.getJSONObject(i);
                ContentValues values = new ContentValues();
                values.put(NotePad.Notes.COLUMN_NAME_TITLE, note.optString("title"));
                values.put(NotePad.Notes.COLUMN_NAME_NOTE, note.optString("note"));
                values.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, note.optLong("created"));
                values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, note.optLong("modified"));
                values.put(NotePad.Notes.COLUMN_NAME_CATEGORY,
                        note.optString("category", "其他"));
                getContentResolver().insert(NotePad.Notes.CONTENT_URI, values);
            }

            requery();
            Toast.makeText(this, getString(R.string.restore_success, array.length()),
                    Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.e(TAG, "restore failed", e);
            Toast.makeText(this, R.string.restore_failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onCreateContextMenu(ContextMenu menu, View view, ContextMenu.ContextMenuInfo menuInfo) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return;
        }

        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);
        if (cursor == null) {
            return;
        }

        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_context_menu, menu);
        menu.setHeaderTitle(cursor.getString(COLUMN_INDEX_TITLE));

        Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(),
                Integer.toString((int) info.id)));
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return false;
        }

        Uri noteUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_URI, info.id);
        int id = item.getItemId();

        if (id == R.id.context_open) {
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_copy) {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newUri(getContentResolver(), "Note", noteUri));
            return true;
        } else if (id == R.id.context_delete) {
            getContentResolver().delete(noteUri, null, null);
            requery();
            return true;
        }
        return super.onContextItemSelected(item);
    }

    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_URI, id);
        String action = getIntent().getAction();

        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }

    private class NoteAdapter extends CursorAdapter {

        NoteAdapter(Context context, Cursor cursor) {
            super(context, cursor, false);
        }

        @Override
        public View newView(Context context, Cursor cursor, ViewGroup parent) {
            return LayoutInflater.from(context).inflate(R.layout.noteslist_item, parent, false);
        }

        @Override
        public void bindView(View view, Context context, Cursor cursor) {
            TextView titleView = (TextView) view.findViewById(R.id.item_title);
            TextView contentView = (TextView) view.findViewById(R.id.item_content);
            TextView categoryView = (TextView) view.findViewById(R.id.item_category);
            TextView timeView = (TextView) view.findViewById(R.id.item_time);

            String title = cursor.getString(COLUMN_INDEX_TITLE);
            if (title == null || title.trim().length() == 0) {
                title = getString(R.string.untitled);
            }
            titleView.setText(title);

            String content = cursor.getString(COLUMN_INDEX_NOTE);
            content = content == null ? "" : content.replaceAll("\\s+", " ").trim();
            contentView.setText(content);
            contentView.setVisibility(content.length() == 0 ? View.GONE : View.VISIBLE);

            String category = cursor.getString(COLUMN_INDEX_CATEGORY);
            if (category == null || category.length() == 0) {
                category = "其他";
            }
            categoryView.setText(category);

            timeView.setText(mDateFormat.format(new Date(cursor.getLong(COLUMN_INDEX_MODIFIED))));
        }
    }
}

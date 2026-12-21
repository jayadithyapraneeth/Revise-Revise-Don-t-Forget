package com.example.reviserevise_dontforget;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AddAndRetrieveTopic extends SQLiteOpenHelper {
    private static final String TAG = "DatabaseHelper";
    private static final int DATABASE_VERSION = 16;
    private static final String DATABASE_NAME = "TopicTitle.db";
    
    public static final String TABLE_CONTENT = "RevisionContent";
    private static final String TABLE_SCHEDULE = "RevisionSchedule";
    private static final String TABLE_IMAGES = "TopicImages";
    private static final String TABLE_SUMMARIES = "AISummaries";
    private static final String TABLE_DELETED = "DeletedContent";
    private static final String TABLE_DAILY_STATS = "DailyStats";
    
    private static final String COL_TOPIC_ID = "topicID";
    private static final String COL_TOPIC_TITLE = "TopicTitle";
    private static final String COL_BULLET_POINTS = "BulletPoints";
    private static final String COL_TOPIC_SUMMARY = "TopicSummary"; // Legacy
    private static final String COL_SUMMARIZED_CONTENT = "SummarizedContent"; // Legacy
    private static final String COL_TOPIC_HASH = "TopicHash";
    
    // Structured summary columns
    private static final String COL_SUMMARY_PARA = "summary_text";
    private static final String COL_ASSIGNMENTS_STR = "assignments";
    private static final String COL_PENDING_TASKS_STR = "pending_tasks";
    private static final String COL_SUBJECTS_STR = "subjects";
    
    // Asynchronous summary status
    private static final String COL_SUMMARY_STATUS = "summary_status"; // 0=none, 1=generating, 2=ready, 3=error
    private static final String COL_SUMMARY_GENERATED_AT = "summary_generated_at";
    private static final String COL_SUMMARY_VERSION = "summary_version"; // To track aggregation changes

    private static final String COL_IMAGES_LEGACY = "blobImages"; 
    private static final String COL_DATE = "date";
    private static final String COL_ADDED_TODAY = "addedtoday";
    
    private static final String COL_IMG_ID = "imgID";
    private static final String COL_IMG_DATA = "imgData";
    
    private static final String COL_DATE_ADDED = "dateadded";
    private static final String COL_FIRST_REVISION = "firstrevision";
    private static final String COL_SECOND_REVISION = "secondrevision";
    private static final String COL_THIRD_REVISION = "thirdrevision";
    private static final String COL_STATUS1 = "status1";
    private static final String COL_STATUS2 = "status2";
    private static final String COL_STATUS3 = "status3";

    // Summary table columns
    private static final String COL_SUMMARY_TYPE = "summaryType"; // 'overall' or 'today'
    private static final String COL_SUMMARY_TEXT = "summaryText";
    private static final String COL_LAST_TOPIC_ID = "lastTopicId";
    private static final String COL_LAST_UPDATED = "lastUpdated";

    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private final SimpleDateFormat displayDateFormat = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault());

    public AddAndRetrieveTopic(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**
     * Constructor for testing to provide a custom database name.
     */
    public AddAndRetrieveTopic(Context context, String dbName) {
        super(context, dbName, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createContentTable = "CREATE TABLE IF NOT EXISTS " + TABLE_CONTENT + "("
                + COL_TOPIC_ID + " TEXT PRIMARY KEY NOT NULL UNIQUE, "
                + COL_TOPIC_TITLE + " TEXT NOT NULL UNIQUE, "
                + COL_BULLET_POINTS + " TEXT NOT NULL, "
                + COL_TOPIC_SUMMARY + " TEXT, "
                + COL_SUMMARIZED_CONTENT + " TEXT, "
                + COL_TOPIC_HASH + " INTEGER, "
                + COL_SUMMARY_PARA + " TEXT, "
                + COL_ASSIGNMENTS_STR + " TEXT, "
                + COL_PENDING_TASKS_STR + " TEXT, "
                + COL_SUBJECTS_STR + " TEXT, "
                + COL_SUMMARY_STATUS + " INTEGER DEFAULT 0, "
                + COL_SUMMARY_GENERATED_AT + " TEXT, "
                + COL_SUMMARY_VERSION + " INTEGER DEFAULT 0, "
                + COL_IMAGES_LEGACY + " BLOB, "  
                + COL_DATE + " TEXT NOT NULL, "
                + COL_ADDED_TODAY + " INTEGER NOT NULL DEFAULT 0)";
        
        String createScheduleTable = "CREATE TABLE IF NOT EXISTS " + TABLE_SCHEDULE + "("
                + COL_DATE_ADDED + " TEXT NOT NULL, "
                + COL_TOPIC_ID + " TEXT PRIMARY KEY NOT NULL UNIQUE, "
                + COL_FIRST_REVISION + " TEXT NOT NULL, "
                + COL_STATUS1 + " INTEGER NOT NULL DEFAULT 0, "
                + COL_SECOND_REVISION + " TEXT NOT NULL, "
                + COL_STATUS2 + " INTEGER NOT NULL DEFAULT 0, "
                + COL_THIRD_REVISION + " TEXT NOT NULL, "
                + COL_STATUS3 + " INTEGER NOT NULL DEFAULT 0)";
        
        String createImagesTable = "CREATE TABLE IF NOT EXISTS " + TABLE_IMAGES + "("
                + COL_IMG_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TOPIC_ID + " TEXT NOT NULL, "
                + COL_IMG_DATA + " BLOB NOT NULL, "
                + "FOREIGN KEY(" + COL_TOPIC_ID + ") REFERENCES " + TABLE_CONTENT + "(" + COL_TOPIC_ID + ") ON DELETE CASCADE)";

        String createSummaryTable = "CREATE TABLE IF NOT EXISTS " + TABLE_SUMMARIES + "("
                + COL_SUMMARY_TYPE + " TEXT PRIMARY KEY, "
                + COL_SUMMARY_TEXT + " TEXT, "
                + COL_LAST_TOPIC_ID + " TEXT, "
                + COL_LAST_UPDATED + " TEXT)";

        String createDeletedTable = "CREATE TABLE IF NOT EXISTS " + TABLE_DELETED + "("
                + COL_TOPIC_ID + " TEXT PRIMARY KEY, "
                + COL_TOPIC_TITLE + " TEXT, "
                + COL_BULLET_POINTS + " TEXT)";

        String createDailyStatsTable = "CREATE TABLE IF NOT EXISTS " + TABLE_DAILY_STATS + "("
                + "date TEXT PRIMARY KEY, "
                + "revision_done INTEGER DEFAULT 0)";
        
        db.execSQL(createContentTable);
        db.execSQL(createScheduleTable);
        db.execSQL(createImagesTable);
        db.execSQL(createSummaryTable);
        db.execSQL(createDeletedTable);
        db.execSQL(createDailyStatsTable);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 4) {
            try { db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_ADDED_TODAY + " INTEGER NOT NULL DEFAULT 0"); } catch (Exception ignored) {}
        }
        if (oldVersion < 6) {
            try { db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_IMAGES_LEGACY + " BLOB"); } catch (Exception ignored) {}
        }
        if (oldVersion < 7) {
            try {
                String createImagesTable = "CREATE TABLE IF NOT EXISTS " + TABLE_IMAGES + "("
                        + COL_IMG_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + COL_TOPIC_ID + " TEXT NOT NULL, "
                        + COL_IMG_DATA + " BLOB NOT NULL, "
                        + "FOREIGN KEY(" + COL_TOPIC_ID + ") REFERENCES " + TABLE_CONTENT + "(" + COL_TOPIC_ID + ") ON DELETE CASCADE)";
                db.execSQL(createImagesTable);
                db.execSQL("INSERT INTO " + TABLE_IMAGES + " (" + COL_TOPIC_ID + ", " + COL_IMG_DATA + ") "
                        + "SELECT " + COL_TOPIC_ID + ", " + COL_IMAGES_LEGACY + " FROM " + TABLE_CONTENT 
                        + " WHERE " + COL_IMAGES_LEGACY + " IS NOT NULL");
            } catch (Exception ignored) {}
        }
        if (oldVersion < 8) {
            try {
                String createSummaryTable = "CREATE TABLE IF NOT EXISTS " + TABLE_SUMMARIES + "("
                        + COL_SUMMARY_TYPE + " TEXT PRIMARY KEY, "
                        + COL_SUMMARY_TEXT + " TEXT, "
                        + COL_LAST_TOPIC_ID + " TEXT, "
                        + COL_LAST_UPDATED + " TEXT)";
                db.execSQL(createSummaryTable);
            } catch (Exception ignored) {}
        }
        if (oldVersion < 9) {
            try { db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_TOPIC_SUMMARY + " TEXT"); } catch (Exception ignored) {}
        }
        if (oldVersion < 10) {
            try { db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUMMARIZED_CONTENT + " TEXT"); } catch (Exception ignored) {}
        }
        if (oldVersion < 11) {
            try { db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_TOPIC_HASH + " INTEGER"); } catch (Exception ignored) {}
        }
        if (oldVersion < 12) {
            try {
                String createDeletedTable = "CREATE TABLE IF NOT EXISTS " + TABLE_DELETED + "("
                        + COL_TOPIC_ID + " TEXT PRIMARY KEY, "
                        + COL_TOPIC_TITLE + " TEXT, "
                        + COL_BULLET_POINTS + " TEXT)";
                db.execSQL(createDeletedTable);
            } catch (Exception ignored) {}
        }
        if (oldVersion < 13) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUMMARY_PARA + " TEXT");
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_ASSIGNMENTS_STR + " TEXT");
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_PENDING_TASKS_STR + " TEXT");
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUBJECTS_STR + " TEXT");
            } catch (Exception ignored) {}
        }
        if (oldVersion < 14) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUMMARY_STATUS + " INTEGER DEFAULT 0");
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUMMARY_GENERATED_AT + " TEXT");
            } catch (Exception ignored) {}
        }
        if (oldVersion < 15) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_CONTENT + " ADD COLUMN " + COL_SUMMARY_VERSION + " INTEGER DEFAULT 0");
                db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DAILY_STATS + "(date TEXT PRIMARY KEY, revision_done INTEGER DEFAULT 0)");
            } catch (Exception ignored) {}
        }
        if(oldVersion < 16) {

        }
    }

    public void clearAllSummaries() {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SUMMARIZED_CONTENT, (String) null);
        values.put(COL_TOPIC_HASH, (String) null);
        values.put(COL_SUMMARY_PARA, (String) null);
        values.put(COL_ASSIGNMENTS_STR, (String) null);
        values.put(COL_PENDING_TASKS_STR, (String) null);
        values.put(COL_SUBJECTS_STR, (String) null);
        values.put(COL_SUMMARY_STATUS, 0);
        values.put(COL_SUMMARY_GENERATED_AT, (String) null);
        values.put(COL_SUMMARY_VERSION, 0);
        db.update(TABLE_CONTENT, values, null, null);
        db.delete(TABLE_SUMMARIES, null, null);
        db.close();
    }

    public void deleteCachedSummary(String type) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_SUMMARIES, COL_SUMMARY_TYPE + " = ?", new String[]{type});
        db.close();
    }

    public List<String> getTopicSummaries(ArrayList<String> topicIds) {
        List<String> summaries = new ArrayList<>();
        if (topicIds == null || topicIds.isEmpty()) return summaries;
        SQLiteDatabase db = getReadableDatabase();
        String placeholders = TextUtils.join(",", Collections.nCopies(topicIds.size(), "?"));
        Cursor c = db.query(TABLE_CONTENT,
                new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS, COL_TOPIC_SUMMARY},
                COL_TOPIC_ID + " IN (" + placeholders + ")",
                topicIds.toArray(new String[0]),
                null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                String title = c.getString(0);
                String summary = c.getString(2);
                
                if (summary != null && !summary.isEmpty()) {
                    summaries.add(summary);
                } else {
                    // Use title only fallback
                    summaries.add(title + " (Summary pending)");
                }
            }
            c.close();
        }
        db.close();
        return summaries;
    }

    public void updateTopicSummaryStructured(String topicId, String summary, String assignments, String pendingTasks, String subjects, String hash) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_SUMMARY_PARA, summary);
        v.put(COL_ASSIGNMENTS_STR, assignments);
        v.put(COL_PENDING_TASKS_STR, pendingTasks);
        v.put(COL_SUBJECTS_STR, subjects);
        v.put(COL_TOPIC_HASH, hash);
        v.put(COL_SUMMARY_STATUS, 2);
        v.put(COL_SUMMARY_GENERATED_AT, getTodayDate());
        // Increment version to trigger aggregation update
        db.execSQL("UPDATE " + TABLE_CONTENT + " SET " + COL_SUMMARY_VERSION + " = " + COL_SUMMARY_VERSION + " + 1 WHERE " + COL_TOPIC_ID + " = ?", new String[]{topicId});
        db.update(TABLE_CONTENT, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
        db.close();
    }

    public void updateSummaryStatus(String topicId, int status) {
        ContentValues v = new ContentValues();
        v.put(COL_SUMMARY_STATUS, status);
        if (status == 2 || status == 3) {
            v.put(COL_SUMMARY_GENERATED_AT, getTodayDate());
        }
        getWritableDatabase().update(TABLE_CONTENT, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
    }

    public int getSummaryStatus(String topicId) {
        Cursor c = getReadableDatabase().query(TABLE_CONTENT,
                new String[]{COL_SUMMARY_STATUS},
                COL_TOPIC_ID + " = ?", new String[]{topicId},
                null, null, null);
        int status = 0;
        if (c != null && c.moveToFirst()) {
            status = c.getInt(0);
            c.close();
        }
        return status;
    }

    public List<StructuredSummary> getStructuredSummaries(ArrayList<String> topicIds) {
        List<StructuredSummary> result = new ArrayList<>();
        if (topicIds == null || topicIds.isEmpty()) return result;
        SQLiteDatabase db = getReadableDatabase();
        String placeholders = TextUtils.join(",", Collections.nCopies(topicIds.size(), "?"));
        String selection = COL_TOPIC_ID + " IN (" + placeholders + ")";
        Cursor c = db.query(TABLE_CONTENT,
                new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS, COL_SUMMARY_PARA, COL_ASSIGNMENTS_STR, COL_PENDING_TASKS_STR, COL_SUBJECTS_STR, COL_SUMMARY_STATUS},
                selection,
                topicIds.toArray(new String[0]), null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                StructuredSummary s = new StructuredSummary();
                s.title = c.getString(0);
                
                s.summary = c.getString(2);
                s.assignments = c.getString(3) != null ? c.getString(3) : "";
                s.pendingTasks = c.getString(4) != null ? c.getString(4) : "";
                s.subjects = c.getString(5) != null ? c.getString(5) : "";
                s.status = c.getInt(6);

                if (s.summary == null || s.summary.isEmpty() || s.status != 2) {
                    // Fallback to title only to keep it clean
                    s.summary = s.title + " (Summary pending)";
                }
                
                result.add(s);
            }
            c.close();
        }
        db.close();
        return result;
    }

    public void setRevisionDoneStatus(boolean done) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("date", getTodayDate());
        v.put("revision_done", done ? 1 : 0);
        db.replace(TABLE_DAILY_STATS, null, v);
        db.close();
    }

    public boolean isRevisionDoneToday() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE_DAILY_STATS, new String[]{"revision_done"}, "date = ?", new String[]{getTodayDate()}, null, null, null);
        boolean done = false;
        if (c != null && c.moveToFirst()) {
            done = c.getInt(0) == 1;
            c.close();
        }
        db.close();
        return done;
    }

    public static class StructuredSummary {
        public String title = "", summary = "", assignments = "", pendingTasks = "", subjects = "";
        public int status = 0;
    }

    public int calculateHash(String title, String content) {
        return (title + content).hashCode();
    }

    public String insertNewTopic(String title, String bulletPoints, List<byte[]> imagesData) {
        SQLiteDatabase db = getWritableDatabase();
        try {
            db.beginTransaction();
            String todayDate = getTodayDate();
            String topicId = String.valueOf(System.currentTimeMillis());
            
            ContentValues contentValues = new ContentValues();
            contentValues.put(COL_TOPIC_ID, topicId);
            contentValues.put(COL_TOPIC_TITLE, title);
            contentValues.put(COL_BULLET_POINTS, bulletPoints);
            contentValues.put(COL_TOPIC_HASH, calculateHash(title, bulletPoints));
            contentValues.put(COL_DATE, todayDate);
            contentValues.put(COL_SUMMARY_STATUS, 0);
            if (db.insert(TABLE_CONTENT, null, contentValues) != -1) {
                if (imagesData != null) {
                    for (byte[] img : imagesData) {
                        ContentValues iv = new ContentValues();
                        iv.put(COL_TOPIC_ID, topicId);
                        iv.put(COL_IMG_DATA, img);
                        db.insert(TABLE_IMAGES, null, iv);
                    }
                }
                ContentValues sv = new ContentValues();
                sv.put(COL_DATE_ADDED, todayDate);
                sv.put(COL_TOPIC_ID, topicId);
                
                Calendar cal = Calendar.getInstance();
                cal.add(Calendar.DATE, 2);   // Exposure 2: 3rd Day (e.g. 8th + 2 = 10th)
                sv.put(COL_FIRST_REVISION, dateFormat.format(cal.getTime()));
                cal.add(Calendar.DATE, 4);   // Exposure 3: 7th Day
                sv.put(COL_SECOND_REVISION, dateFormat.format(cal.getTime()));
                cal.add(Calendar.DATE, 7);   // Exposure 4: 14th Day
                sv.put(COL_THIRD_REVISION, dateFormat.format(cal.getTime()));
                
                sv.put(COL_STATUS1, 0);
                sv.put(COL_STATUS2, 0);
                sv.put(COL_STATUS3, 0);
                db.insert(TABLE_SCHEDULE, null, sv);
                db.setTransactionSuccessful();
                return topicId;
            }
        } catch (Exception ignored) {} finally {
            db.endTransaction();
            db.close();
        }
        return null;
    }

    public int updateTopic(String topicId, String title, String bulletPoints, List<byte[]> imagesData) {
        SQLiteDatabase db = getWritableDatabase();
        try {
            db.beginTransaction();
            ContentValues v = new ContentValues();
            v.put(COL_TOPIC_TITLE, title);
            v.put(COL_BULLET_POINTS, bulletPoints);
            v.put(COL_TOPIC_HASH, calculateHash(title, bulletPoints));
            int rows = db.update(TABLE_CONTENT, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
            if (imagesData != null) {
                db.delete(TABLE_IMAGES, COL_TOPIC_ID + " = ?", new String[]{topicId});
                for (byte[] img : imagesData) {
                    ContentValues iv = new ContentValues();
                    iv.put(COL_TOPIC_ID, topicId);
                    iv.put(COL_IMG_DATA, img);
                    db.insert(TABLE_IMAGES, null, iv);
                }
            }
            db.setTransactionSuccessful();
            return rows;
        } catch (Exception ignored) {} finally {
            db.endTransaction();
            db.close();
        }
        return 0;
    }

    public int markAsRead(String topicId) {
        SQLiteDatabase db = getWritableDatabase();
        int updated = 0;
        try {
            String today = getTodayDate();
            Cursor c = db.query(TABLE_SCHEDULE, null, COL_TOPIC_ID + " = ?", new String[]{topicId}, null, null, null);
            if (c != null && c.moveToFirst()) {
                ContentValues v = new ContentValues();
                if (today.equals(c.getString(c.getColumnIndexOrThrow(COL_FIRST_REVISION)))) v.put(COL_STATUS1, 1);
                else if (today.equals(c.getString(c.getColumnIndexOrThrow(COL_SECOND_REVISION)))) v.put(COL_STATUS2, 1);
                else if (today.equals(c.getString(c.getColumnIndexOrThrow(COL_THIRD_REVISION)))) v.put(COL_STATUS3, 1);
                if (v.size() > 0) updated = db.update(TABLE_SCHEDULE, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
                c.close();
            }
        } catch (Exception ignored) {} finally { db.close(); }
        return updated;
    }

    public ArrayList<String> getRevisionTodayTopicIds() {
        ArrayList<String> ids = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String today = getTodayDate();
        // Use a query that includes all topics scheduled for today
        Cursor c = db.query(TABLE_SCHEDULE, new String[]{COL_TOPIC_ID},
                COL_FIRST_REVISION + " = ? OR " + COL_SECOND_REVISION + " = ? OR " + COL_THIRD_REVISION + " = ?",
                new String[]{today, today, today}, null, null, null);
        if (c != null) {
            while (c.moveToNext()) ids.add(c.getString(0));
            c.close();
        }
        return ids;
    }

    public ArrayList<String> getTopicsAddedTodayIds() {
        ArrayList<String> ids = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE_CONTENT, new String[]{COL_TOPIC_ID}, COL_DATE + " = ?", new String[]{getTodayDate()}, null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                String id = c.getString(0);
                Log.d("Database", "Topic added today: " + id);
                ids.add(id);
            }
            c.close();
        }
        return ids;
    }

    public Cursor getTodayTopics() {
        SQLiteDatabase db = getReadableDatabase();
        String today = getTodayDate();
        // Return cursor for all topics scheduled for today regardless of status
        return db.query(TABLE_SCHEDULE, new String[]{COL_TOPIC_ID},
                COL_FIRST_REVISION + " = ? OR " + COL_SECOND_REVISION + " = ? OR " + COL_THIRD_REVISION + " = ?",
                new String[]{today, today, today}, null, null, null);
    }

    public Cursor getDashboardContent() {
        SQLiteDatabase db = getReadableDatabase();
        String today = getTodayDate();
        String selection = "(" + COL_FIRST_REVISION + " = ? AND " + COL_STATUS1 + " != 1) OR " +
                          "(" + COL_SECOND_REVISION + " = ? AND " + COL_STATUS2 + " != 1) OR " +
                          "(" + COL_THIRD_REVISION + " = ? AND " + COL_STATUS3 + " != 1) OR " +
                          COL_STATUS1 + " >= 2 OR " + COL_STATUS2 + " >= 2 OR " + COL_STATUS3 + " >= 2";
        return db.query(TABLE_SCHEDULE, null, selection, new String[]{today, today, today}, null, null, null);
    }

    public List<byte[]> getTopicImages(String topicId) {
        List<byte[]> images = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_IMAGES, new String[]{COL_IMG_DATA}, COL_TOPIC_ID + " = ?", new String[]{topicId}, null, null, COL_IMG_ID + " ASC");
        if (cursor != null) {
            while (cursor.moveToNext()) images.add(cursor.getBlob(0));
            cursor.close();
        }
        db.close();
        return images;
    }

    public Cursor retrieveTopic(String topicId) {
        return getReadableDatabase().query(TABLE_CONTENT, 
                new String[]{COL_DATE, COL_TOPIC_TITLE, COL_BULLET_POINTS, COL_SUMMARY_PARA, COL_TOPIC_HASH, COL_SUMMARY_STATUS, COL_SUMMARY_GENERATED_AT}, 
                COL_TOPIC_ID + " = ?", new String[]{topicId}, null, null, null);
    }

    public void updateTopicSummary(String topicId, String summary, String summarizedContent) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_TOPIC_SUMMARY, summary);
        v.put(COL_SUMMARIZED_CONTENT, summarizedContent);
        db.update(TABLE_CONTENT, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
        db.close();
    }

    public Cursor retrieveTopicTitle(ArrayList<String> ids) {
        if (ids == null || ids.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            sb.append(COL_TOPIC_ID).append(" = ?");
            if (i < ids.size() - 1) sb.append(" OR ");
        }
        return getReadableDatabase().query(TABLE_CONTENT, new String[]{COL_TOPIC_ID, COL_TOPIC_TITLE}, sb.toString(), ids.toArray(new String[0]), null, null, null);
    }

    public Cursor fetchAllTopics() {
        return getReadableDatabase().query(TABLE_CONTENT, new String[]{COL_DATE, COL_TOPIC_TITLE, COL_TOPIC_ID}, null, null, null, null, COL_DATE + " ASC, " + COL_TOPIC_ID + " ASC");
    }

    public List<String> getAllTopicContents() {
        List<String> contents = new ArrayList<>();
        Cursor c = getReadableDatabase().query(TABLE_CONTENT, new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS}, null, null, null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                contents.add("<TOPIC>\n<TITLE>" + c.getString(0) + "</TITLE>\n<BODY>" + c.getString(1) + "</BODY>\n</TOPIC>");
            }
            c.close();
        }
        return contents;
    }

    public List<String> getTodayTopicContents() {
        List<String> contents = new ArrayList<>();
        Cursor c = getReadableDatabase().query(TABLE_CONTENT, new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS}, COL_DATE + " = ?", new String[]{getTodayDate()}, null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                contents.add("<TOPIC>\n<TITLE>" + c.getString(0) + "</TITLE>\n<BODY>" + c.getString(1) + "</BODY>\n</TOPIC>");
            }
            c.close();
        }
        return contents;
    }

    public void deleteTopic(String topicId) {
        SQLiteDatabase db = getWritableDatabase();
        try {
            db.beginTransaction();
            // Move to deleted table first
            Cursor c = db.query(TABLE_CONTENT, new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS}, COL_TOPIC_ID + " = ?", new String[]{topicId}, null, null, null);
            if (c != null && c.moveToFirst()) {
                ContentValues dv = new ContentValues();
                dv.put(COL_TOPIC_ID, topicId);
                dv.put(COL_TOPIC_TITLE, c.getString(0));
                dv.put(COL_BULLET_POINTS, c.getString(1));
                db.insertWithOnConflict(TABLE_DELETED, null, dv, SQLiteDatabase.CONFLICT_REPLACE);
                c.close();
            }

            db.delete(TABLE_CONTENT, COL_TOPIC_ID + " = ?", new String[]{topicId});
            db.delete(TABLE_SCHEDULE, COL_TOPIC_ID + " = ?", new String[]{topicId});
            db.delete(TABLE_IMAGES, COL_TOPIC_ID + " = ?", new String[]{topicId});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            db.close();
        }
    }

    public List<String> getDeletedTopics() {
        List<String> contents = new ArrayList<>();
        Cursor c = getReadableDatabase().query(TABLE_DELETED, new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS}, null, null, null, null, null);
        if (c != null) {
            while (c.moveToNext()) {
                contents.add("<TITLE>" + c.getString(0) + "</TITLE>\n<BODY>" + c.getString(1) + "</BODY>");
            }
            c.close();
        }
        return contents;
    }

    public void clearDeletedTopics() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_DELETED, null, null);
        db.close();
    }

    public void resetStaleGeneratingStatuses() {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_SUMMARY_STATUS, 3);
        db.update(TABLE_CONTENT, v, COL_SUMMARY_STATUS + " = 1", null);
        db.close();
    }

    public void forceRevisionToday(String topicId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_FIRST_REVISION, getTodayDate());
        v.put(COL_STATUS1, 0);
        db.update(TABLE_SCHEDULE, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
        db.close();
    }

    public ArrayList<String> updateScheduleIfNotCovered() {
        SQLiteDatabase db = getWritableDatabase();
        ArrayList<String> pending = new ArrayList<>();
        try {
            String today = getTodayDate();
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DATE, -1);
            String yesterday = dateFormat.format(cal.getTime());
            
            Cursor c = db.query(TABLE_SCHEDULE, null, COL_FIRST_REVISION + " = ? OR " + COL_SECOND_REVISION + " = ? OR " + COL_THIRD_REVISION + " = ?", new String[]{yesterday, yesterday, yesterday}, null, null, null);
            if (c != null) {
                while (c.moveToNext()) {
                    String tid = c.getString(c.getColumnIndexOrThrow(COL_TOPIC_ID));
                    if (yesterday.equals(c.getString(c.getColumnIndexOrThrow(COL_FIRST_REVISION))) && c.getInt(c.getColumnIndexOrThrow(COL_STATUS1)) != 1) {
                        db.execSQL("UPDATE " + TABLE_SCHEDULE + " SET " + COL_FIRST_REVISION + " = ?, " + COL_STATUS1 + " = 2 WHERE " + COL_TOPIC_ID + " = ?", new String[]{today, tid});
                        pending.add(tid);
                    } else if (yesterday.equals(c.getString(c.getColumnIndexOrThrow(COL_SECOND_REVISION))) && c.getInt(c.getColumnIndexOrThrow(COL_STATUS2)) != 1) {
                        db.execSQL("UPDATE " + TABLE_SCHEDULE + " SET " + COL_SECOND_REVISION + " = ?, " + COL_STATUS2 + " = 2 WHERE " + COL_TOPIC_ID + " = ?", new String[]{today, tid});
                        pending.add(tid);
                    } else if (yesterday.equals(c.getString(c.getColumnIndexOrThrow(COL_THIRD_REVISION))) && c.getInt(c.getColumnIndexOrThrow(COL_STATUS3)) != 1) {
                        db.execSQL("UPDATE " + TABLE_SCHEDULE + " SET " + COL_THIRD_REVISION + " = ?, " + COL_STATUS3 + " = 2 WHERE " + COL_TOPIC_ID + " = ?", new String[]{today, tid});
                        pending.add(tid);
                    }
                }
                c.close();
            }
        } catch (Exception ignored) {} finally { db.close(); }
        return pending;
    }

    public int topicsAddedToday() {
        Cursor c = getReadableDatabase().query(TABLE_CONTENT, null, COL_DATE + " = ?", new String[]{getTodayDate()}, null, null, null);
        int count = c != null ? c.getCount() : 0;
        if (c != null) c.close();
        return count;
    }

    public void incrementTopicsCountAddedToday() { }

    private String getTodayDate() { return dateFormat.format(Calendar.getInstance().getTime()); }

    public void saveSummary(String type, String text, String lastTopicId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(COL_SUMMARY_TYPE, type);
        v.put(COL_SUMMARY_TEXT, text);
        v.put(COL_LAST_TOPIC_ID, lastTopicId);
        v.put(COL_LAST_UPDATED, getTodayDate());
        db.replace(TABLE_SUMMARIES, null, v);
        db.close();
    }

    public SummaryData getSavedSummary(String type) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE_SUMMARIES, null, COL_SUMMARY_TYPE + " = ?", new String[]{type}, null, null, null);
        SummaryData data = null;
        if (c != null && c.moveToFirst()) {
            data = new SummaryData(
                c.getString(c.getColumnIndexOrThrow(COL_SUMMARY_TEXT)),
                c.getString(c.getColumnIndexOrThrow(COL_LAST_TOPIC_ID)),
                c.getString(c.getColumnIndexOrThrow(COL_LAST_UPDATED))
            );
            c.close();
        }
        db.close();
        return data;
    }

    public String getDataStateKey(boolean todayOnly) {
        SQLiteDatabase db = getReadableDatabase();
        String selection = todayOnly ? COL_DATE + " = ?" : null;
        String[] selectionArgs = todayOnly ? new String[]{getTodayDate()} : null;
        
        // Sum of hashes and count of rows creates a unique key for the current state
        // include SUM(summary_version) to detect individual summary updates
        Cursor c = db.rawQuery("SELECT COUNT(*), SUM(" + COL_TOPIC_HASH + "), SUM(" + COL_SUMMARY_VERSION + ") FROM " + TABLE_CONTENT + 
                (todayOnly ? " WHERE " + COL_DATE + " = ?" : ""), selectionArgs);
        
        // Also count deleted items to force sync even if topic count is same (e.g. 1 delete + 1 add)
        Cursor cd = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_DELETED, null);
        
        String key = "";
        if (c != null && c.moveToFirst()) {
            long deletedCount = 0;
            if (cd != null && cd.moveToFirst()) {
                deletedCount = cd.getLong(0);
                cd.close();
            }
            key = "v7:" + c.getLong(0) + ":" + c.getLong(1) + ":" + c.getLong(2) + ":" + deletedCount;
            c.close();
        }
        db.close();
        return key;
    }

    public List<String> getNewTopicsSince(String lastId, boolean todayOnly) {
        List<String> contents = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String selection;
        String[] selectionArgs;
        if (todayOnly) {
            selection = COL_DATE + " = ? AND " + COL_TOPIC_ID + " > ?";
            selectionArgs = new String[]{getTodayDate(), lastId};
        } else {
            selection = COL_TOPIC_ID + " > ?";
            selectionArgs = new String[]{lastId};
        }
        Cursor c = db.query(TABLE_CONTENT, new String[]{COL_TOPIC_TITLE, COL_BULLET_POINTS}, selection, selectionArgs, null, null, COL_TOPIC_ID + " ASC");
        if (c != null) {
            while (c.moveToNext()) {
                contents.add("<TOPIC>\n<TITLE>" + c.getString(0) + "</TITLE>\n<BODY>" + c.getString(1) + "</BODY>\n</TOPIC>");
            }
            c.close();
        }
        db.close();
        return contents;
    }

    public static class SummaryData {
        public String text;
        public String lastTopicId;
        public String lastUpdated;
        public SummaryData(String text, String lastTopicId, String lastUpdated) {
            this.text = text;
            this.lastTopicId = lastTopicId;
            this.lastUpdated = lastUpdated;
        }
    }

    public String getDisplayDate(String d) {
        try { return displayDateFormat.format(dateFormat.parse(d)); } catch (Exception e) { return d; }
    }

    public int getThemeColor(Context context, int attr) {
        TypedValue typedValue = new TypedValue();
        context.getTheme().resolveAttribute(attr, typedValue, true);
        return typedValue.data;
    }

    /**
     * Sets a specific revision's date and status. Used for testing pending states.
     * @param revisionIndex 0 = first, 1 = second, 2 = third
     */
    public void setTopicStatusForTesting(String topicId, int revisionIndex, String date, int status) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        switch (revisionIndex) {
            case 0: v.put(COL_FIRST_REVISION, date); v.put(COL_STATUS1, status); break;
            case 1: v.put(COL_SECOND_REVISION, date); v.put(COL_STATUS2, status); break;
            case 2: v.put(COL_THIRD_REVISION, date); v.put(COL_STATUS3, status); break;
        }
        db.update(TABLE_SCHEDULE, v, COL_TOPIC_ID + " = ?", new String[]{topicId});
        db.close();
    }

    /**
     * Returns [totalScheduledToday, doneToday].
     * Used for the "Today's Revisions" header.
     */
    public int[] getTodayRevisionStats() {
        SQLiteDatabase db = getReadableDatabase();
        String today = getTodayDate();

        Cursor totalCursor = db.query(TABLE_SCHEDULE, new String[]{COL_TOPIC_ID},
                COL_FIRST_REVISION + " = ? OR " + COL_SECOND_REVISION + " = ? OR " + COL_THIRD_REVISION + " = ?",
                new String[]{today, today, today}, null, null, null);
        int total = totalCursor != null ? totalCursor.getCount() : 0;
        if (totalCursor != null) totalCursor.close();

        Cursor doneCursor = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_SCHEDULE + " WHERE " +
                        "(" + COL_FIRST_REVISION + " = ? AND " + COL_STATUS1 + " = 1) OR " +
                        "(" + COL_SECOND_REVISION + " = ? AND " + COL_STATUS2 + " = 1) OR " +
                        "(" + COL_THIRD_REVISION + " = ? AND " + COL_STATUS3 + " = 1)",
                new String[]{today, today, today});
        int done = 0;
        if (doneCursor != null && doneCursor.moveToFirst()) {
            done = doneCursor.getInt(0);
            doneCursor.close();
        }
        db.close();
        return new int[]{total, done};
    }

    /**
     * Returns a human-readable revision status for the given topic.
     * Used in EditTopic header.
     */
    public String getTopicRevisionStatusText(String topicId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(TABLE_SCHEDULE,
                new String[]{COL_FIRST_REVISION, COL_STATUS1, COL_SECOND_REVISION, COL_STATUS2, COL_THIRD_REVISION, COL_STATUS3},
                COL_TOPIC_ID + " = ?", new String[]{topicId}, null, null, null);

        if (c == null || !c.moveToFirst()) {
            if (c != null) c.close();
            db.close();
            return "Not scheduled";
        }

        String today = getTodayDate();
        boolean scheduledToday = false;
        boolean allDone = true;
        boolean pending = false;
        int done = 0;

        for (int i = 0; i < 6; i += 2) {
            String revDate = c.getString(i);
            int status = c.getInt(i + 1);
            if (today.equals(revDate)) scheduledToday = true;
            if (status == 0) allDone = false;
            if (status == 1) done++;
            if (status >= 2) pending = true;
        }
        c.close();
        db.close();

        if (pending) return "Revision pending";
        if (allDone) return "Done today";
        if (scheduledToday) return "Scheduled today (" + done + "/3)";
        return "Not needed";
    }
}

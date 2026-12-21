package com.example.reviserevise_dontforget;

import android.content.Context;
import android.database.Cursor;
import android.util.Log;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AppFunctionalityTest {

    private static final String TAG = "AppFunctionalityTest";
    private Context context;
    private AddAndRetrieveTopic db;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        // Use a dedicated test database name to avoid affecting production data
        db = new AddAndRetrieveTopic(context, "Test_TopicTitle.db");
    }

    @After
    public void tearDown() {
        // Clean up test database only
        context.deleteDatabase("Test_TopicTitle.db");
        db.close();
    }

    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    // 1. ADD DUMMY TOPICS
    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    @Test
    public void testAddDummyTopics() {
        Log.d(TAG, "â–¶ Testing: Add Dummy Topics");

        String id1 = db.insertNewTopic("Android Basics",
                "Android uses Activities and Fragments.\nSQLite is embedded.", null);
        String id2 = db.insertNewTopic("Java Threads",
                "Use ExecutorService for thread pools.\nSynchronize shared resources.", null);
        String id3 = db.insertNewTopic("Networking",
                "TCP/IP is connection-oriented.\nUse OkHttp for HTTP requests.", null);

        assertNotNull("Topic 1 should be inserted", id1);
        assertNotNull("Topic 2 should be inserted", id2);
        assertNotNull("Topic 3 should be inserted", id3);

        assertEquals("3 topics should be added today", 3, db.topicsAddedToday());

        Cursor c = db.fetchAllTopics();
        assertNotNull(c);
        assertEquals("Cursor should have 3 rows", 3, c.getCount());
        c.close();

        Log.d(TAG, "âœ” Add Dummy Topics passed");
    }

    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    // 2. TODAY'S REVISION LIST
    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    @Test
    public void testTodayRevisionsList() {
        Log.d(TAG, "â–¶ Testing: Today's Revision List");

        String id = db.insertNewTopic("Physics", "Newton's laws of motion.", null);
        assertNotNull(id);

        // Force first revision to today
        db.forceRevisionToday(id);

        ArrayList<String> todayIds = db.getRevisionTodayTopicIds();
        assertTrue("Topic should appear in today's revisions",
                todayIds.contains(id));

        // After marking as read, it should still be counted as scheduled today
        db.markAsRead(id);
        int[] stats = db.getTodayRevisionStats();
        assertEquals("Total scheduled today", 1, stats[0]);
        assertEquals("Done today", 1, stats[1]);

        Log.d(TAG, "âœ” Today's Revision List passed");
    }

    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    // 3. PENDING TOPICS
    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    @Test
    public void testPendingTopics() {
        Log.d(TAG, "â–¶ Testing: Pending Topics");

        String id = db.insertNewTopic("Chemistry", "Periodic table groups.", null);
        assertNotNull(id);

        // Simulate a missed revision by setting status1 = 2 (pending) and setting date to yesterday
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DATE, -1);
        String yesterday = sdf.format(cal.getTime());

        db.setTopicStatusForTesting(id, 0, yesterday, 2);

        Cursor dashboard = db.getDashboardContent();
        assertNotNull(dashboard);
        boolean found = false;
        while (dashboard.moveToNext()) {
            if (id.equals(dashboard.getString(dashboard.getColumnIndexOrThrow("topicID")))) {
                found = true;
                break;
            }
        }
        dashboard.close();
        assertTrue("Pending topic should appear in dashboard", found);

        Log.d(TAG, "âœ” Pending Topics passed");
    }

    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    // 4. TODAY'S REVISION SUMMARY CARD
    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    @Test
    public void testTodaySummaryCard() {
        Log.d(TAG, "â–¶ Testing: Today's Summary Card");

        String id1 = db.insertNewTopic("HTML", "HTML defines structure.", null);
        String id2 = db.insertNewTopic("CSS", "CSS defines styling.", null);
        assertNotNull(id1);
        assertNotNull(id2);

        // Manually populate structured summaries
        db.updateTopicSummaryStructured(id1,
                "HTML forms the skeleton of a webpage.",
                "Build a portfolio page by Friday.",
                "Complete flexbox exercises.",
                "HTML", String.valueOf("test".hashCode()));
        db.updateTopicSummaryStructured(id2,
                "CSS handles colors, layouts, and typography.",
                "None",
                "Revise grid layout.",
                "CSS", String.valueOf("test2".hashCode()));

        ArrayList<String> ids = new ArrayList<>();
        ids.add(id1);
        ids.add(id2);

        List<AddAndRetrieveTopic.StructuredSummary> summaries = db.getStructuredSummaries(ids);
        assertEquals("Should return 2 summaries", 2, summaries.size());

        int readyCount = 0;
        for (AddAndRetrieveTopic.StructuredSummary s : summaries) {
            if (s.status == 2) readyCount++;
            assertNotNull(s.summary);
            assertTrue("Summary should not be empty", s.summary.length() > 0);
        }
        assertEquals("Both summaries should be ready", 2, readyCount);

        Log.d(TAG, "âœ” Today's Summary Card passed");
    }

    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    // 5. NOTIFICATION CONTENT
    // â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•â•
    @Test
    public void testNotificationContent() {
        Log.d(TAG, "â–¶ Testing: Notification Content");

        String id1 = db.insertNewTopic("Math", "Differentiation rules.", null);
        String id2 = db.insertNewTopic("English", "Essay structure.", null);
        assertNotNull(id1);
        assertNotNull(id2);

        // Force both to be due today
        db.forceRevisionToday(id1);
        db.forceRevisionToday(id2);

        Cursor today = db.getTodayTopics();
        assertNotNull(today);
        int todayCount = today.getCount();
        today.close();

        assertEquals("Today's topics count should be 2", 2, todayCount);

        // Simulate pending topics
        String id3 = db.insertNewTopic("History", "World War II timeline.", null);
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DATE, -1);
        String yesterday = sdf.format(cal.getTime());
        db.setTopicStatusForTesting(id3, 0, yesterday, 2);

        ArrayList<String> pending = db.updateScheduleIfNotCovered();
        assertNotNull(pending);
        assertTrue("Pending list should not be empty", pending.size() >= 1);

        // Build notification text
        String notificationText;
        if (pending.size() > 0 && todayCount > 0) {
            notificationText = "You have " + pending.size() + " pending and " + todayCount + " new topics";
        } else if (todayCount > 0) {
            notificationText = "You have " + todayCount + " topics today";
        } else {
            notificationText = "You are free today";
        }

        assertTrue("Notification should mention topics", notificationText.contains("topics"));

        Log.d(TAG, "âœ” Notification Content passed");
        Log.d(TAG, "  Content: " + notificationText);
    }
}

package com.finsightai.web.split;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Transactional SQLite database powering Split & Settle locally:
 * - Connections (with status: CONNECTED, PENDING_RECEIVED, PENDING_SENT, REJECTED)
 * - Groups & group members
 * - Split expenses & participant-wise shares/payments
 * - Two-step Settlements (AWAITING_CONFIRMATION -> CONFIRMED / REJECTED)
 * - Recurring splits
 * - Notifications
 * - Audit log for all financial & group changes
 *
 * Uses integer paise (100 = ₹1.00), UNIQUE client_ref keys to prevent duplicates,
 * and atomic DB transactions for every financial mutation.
 */
public class SplitDatabase extends SQLiteOpenHelper {

    public static final String ME_KEY = "ME";
    public static final String ME_NAME = "You";

    public static final String CONN_CONNECTED = "CONNECTED";
    public static final String CONN_PENDING_RECEIVED = "PENDING_RECEIVED";
    public static final String CONN_PENDING_SENT = "PENDING_SENT";
    public static final String CONN_REJECTED = "REJECTED";

    public static final String SETTLE_AWAITING = "AWAITING_CONFIRMATION";
    public static final String SETTLE_CONFIRMED = "CONFIRMED";
    public static final String SETTLE_REJECTED = "REJECTED";

    public static final String DIR_I_PAID = "I_PAID";
    public static final String DIR_THEY_PAID = "THEY_PAID";

    private static final String DB_NAME = "finsight_split_settle.db";
    private static final int DB_VERSION = 1;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile SplitDatabase instance;

    public static SplitDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (SplitDatabase.class) {
                if (instance == null) {
                    instance = new SplitDatabase(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private SplitDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    // ---- Lightweight models ----

    public static final class Connection {
        public final long id;
        public final String displayName;
        public final String handle; // email / username / phone
        public final String phone;
        public final String status;
        public final long createdAt;

        public Connection(long id, String displayName, String handle, String phone, String status, long createdAt) {
            this.id = id;
            this.displayName = displayName;
            this.handle = handle;
            this.phone = phone != null ? phone : "";
            this.status = status;
            this.createdAt = createdAt;
        }

        public String personKey() {
            return "CONN_" + id;
        }
    }

    public static final class SplitGroup {
        public final long id;
        public final String name;
        public final String tag;
        public final long createdAt;
        public int memberCount;
        public long totalSharedPaise;

        public SplitGroup(long id, String name, String tag, long createdAt) {
            this.id = id;
            this.name = name;
            this.tag = tag != null ? tag : "Friends";
            this.createdAt = createdAt;
        }
    }

    public static final class ParticipantInput {
        public final String personKey;
        public final String personName;
        public final long sharePaise;
        public final long paidPaise;

        public ParticipantInput(String personKey, String personName, long sharePaise, long paidPaise) {
            this.personKey = personKey;
            this.personName = personName;
            this.sharePaise = sharePaise;
            this.paidPaise = paidPaise;
        }
    }

    public static final class SplitExpense {
        public final long id;
        public final String clientRef;
        public final String title;
        public final long totalPaise;
        public final String category;
        public final String description;
        public final long dateMillis;
        public final long groupId;
        public final String groupName;
        public final SplitMethod method;
        public final long myPaidPaise;
        public final long mySharePaise;
        public final long recoverablePaise;
        public final long outstandingPaise;
        public final String status; // PENDING / SETTLED
        public final int participantCount;
        public final String paidBySummary;

        public SplitExpense(
                long id, String clientRef, String title, long totalPaise, String category,
                String description, long dateMillis, long groupId, String groupName,
                SplitMethod method, long myPaidPaise, long mySharePaise,
                long recoverablePaise, long outstandingPaise, String status,
                int participantCount, String paidBySummary
        ) {
            this.id = id;
            this.clientRef = clientRef;
            this.title = title;
            this.totalPaise = totalPaise;
            this.category = category;
            this.description = description != null ? description : "";
            this.dateMillis = dateMillis;
            this.groupId = groupId;
            this.groupName = groupName != null ? groupName : "";
            this.method = method;
            this.myPaidPaise = myPaidPaise;
            this.mySharePaise = mySharePaise;
            this.recoverablePaise = recoverablePaise;
            this.outstandingPaise = outstandingPaise;
            this.status = status;
            this.participantCount = participantCount;
            this.paidBySummary = paidBySummary != null ? paidBySummary : "";
        }
    }

    public static final class Settlement {
        public final long id;
        public final String clientRef;
        public final String personKey;
        public final String personName;
        public final long amountPaise;
        public final String direction; // I_PAID or THEY_PAID
        public final String status; // AWAITING_CONFIRMATION, CONFIRMED, REJECTED
        public final String note;
        public final long createdAt;
        public final long confirmedAt;

        public Settlement(long id, String clientRef, String personKey, String personName,
                          long amountPaise, String direction, String status,
                          String note, long createdAt, long confirmedAt) {
            this.id = id;
            this.clientRef = clientRef;
            this.personKey = personKey;
            this.personName = personName;
            this.amountPaise = amountPaise;
            this.direction = direction;
            this.status = status;
            this.note = note != null ? note : "";
            this.createdAt = createdAt;
            this.confirmedAt = confirmedAt;
        }
    }

    public static final class RecurringSplit {
        public final long id;
        public final String title;
        public final long amountPaise;
        public final String category;
        public final String frequency;
        public final long nextDueMillis;
        public final long groupId;
        public final boolean active;

        public RecurringSplit(long id, String title, long amountPaise, String category,
                              String frequency, long nextDueMillis, long groupId, boolean active) {
            this.id = id;
            this.title = title;
            this.amountPaise = amountPaise;
            this.category = category;
            this.frequency = frequency;
            this.nextDueMillis = nextDueMillis;
            this.groupId = groupId;
            this.active = active;
        }
    }

    public static final class SplitNotification {
        public final long id;
        public final String type;
        public final String title;
        public final String message;
        public final long createdAt;
        public final boolean isRead;

        public SplitNotification(long id, String type, String title, String message, long createdAt, boolean isRead) {
            this.id = id;
            this.type = type;
            this.title = title;
            this.message = message;
            this.createdAt = createdAt;
            this.isRead = isRead;
        }
    }

    public static final class DashboardSummary {
        public long totalIOwePaise;
        public long totalOwedToMePaise;
        public long totalSharedPaise;
        public long totalMyNetExpensePaise;
        public int pendingSettlementsCount;
        public int unreadNotificationsCount;
    }

    public static final class PersonBalance {
        public final String personKey;
        public final String personName;
        public final long netPaise; // + they owe me, - I owe them

        public PersonBalance(String personKey, String personName, long netPaise) {
            this.personKey = personKey;
            this.personName = personName;
            this.netPaise = netPaise;
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE connections ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "display_name TEXT NOT NULL, "
                + "handle TEXT NOT NULL UNIQUE, "
                + "phone TEXT, "
                + "status TEXT NOT NULL, "
                + "created_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE split_groups ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "tag TEXT NOT NULL, "
                + "created_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE split_group_members ("
                + "group_id INTEGER NOT NULL, "
                + "member_key TEXT NOT NULL, "
                + "member_name TEXT NOT NULL, "
                + "PRIMARY KEY(group_id, member_key))");

        db.execSQL("CREATE TABLE split_expenses ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "client_ref TEXT NOT NULL UNIQUE, "
                + "title TEXT NOT NULL, "
                + "total_paise INTEGER NOT NULL, "
                + "category TEXT NOT NULL, "
                + "description TEXT, "
                + "date_millis INTEGER NOT NULL, "
                + "group_id INTEGER NOT NULL DEFAULT 0, "
                + "group_name TEXT, "
                + "split_method TEXT NOT NULL, "
                + "my_paid_paise INTEGER NOT NULL, "
                + "my_share_paise INTEGER NOT NULL, "
                + "recoverable_paise INTEGER NOT NULL, "
                + "outstanding_paise INTEGER NOT NULL, "
                + "status TEXT NOT NULL, "
                + "created_at INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE split_participants ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "expense_id INTEGER NOT NULL, "
                + "person_key TEXT NOT NULL, "
                + "person_name TEXT NOT NULL, "
                + "share_paise INTEGER NOT NULL, "
                + "paid_paise INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE settlements ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "client_ref TEXT NOT NULL UNIQUE, "
                + "person_key TEXT NOT NULL, "
                + "person_name TEXT NOT NULL, "
                + "amount_paise INTEGER NOT NULL, "
                + "direction TEXT NOT NULL, "
                + "status TEXT NOT NULL, "
                + "note TEXT, "
                + "created_at INTEGER NOT NULL, "
                + "confirmed_at INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE recurring_splits ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "title TEXT NOT NULL, "
                + "amount_paise INTEGER NOT NULL, "
                + "category TEXT NOT NULL, "
                + "frequency TEXT NOT NULL, "
                + "next_due_millis INTEGER NOT NULL, "
                + "group_id INTEGER NOT NULL DEFAULT 0, "
                + "active INTEGER NOT NULL DEFAULT 1)");

        db.execSQL("CREATE TABLE split_notifications ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "type TEXT NOT NULL, "
                + "title TEXT NOT NULL, "
                + "message TEXT NOT NULL, "
                + "created_at INTEGER NOT NULL, "
                + "is_read INTEGER NOT NULL DEFAULT 0)");

        db.execSQL("CREATE TABLE split_audit_log ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "entity_type TEXT NOT NULL, "
                + "entity_id INTEGER NOT NULL, "
                + "action TEXT NOT NULL, "
                + "details TEXT, "
                + "created_at INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    public static String newClientRef(String prefix) {
        return prefix + System.currentTimeMillis() + Integer.toHexString(RANDOM.nextInt(0xFFFFF));
    }

    // ---- Connections ----

    public synchronized long addConnectionRequest(String displayName, String handle, String phone, String initialStatus) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("display_name", displayName.trim());
        cv.put("handle", handle.trim().toLowerCase(Locale.US));
        cv.put("phone", phone != null ? phone.trim() : "");
        cv.put("status", initialStatus);
        cv.put("created_at", now);

        db.beginTransaction();
        try {
            long id = db.insertWithOnConflict("connections", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            if (id != -1) {
                insertNotificationTx(db, "CONNECTION",
                        CONN_PENDING_SENT.equals(initialStatus) ? "Connection Request Sent" : "New Connection Request",
                        displayName.trim() + " (" + handle.trim() + ")", now);
                insertAuditTx(db, "CONNECTION", id, "CREATE", "Status=" + initialStatus, now);
            }
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void updateConnectionStatus(long connectionId, String newStatus, String displayName) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("status", newStatus);
            db.update("connections", cv, "id = ?", new String[]{String.valueOf(connectionId)});
            if (CONN_CONNECTED.equals(newStatus)) {
                insertNotificationTx(db, "CONNECTION_ACCEPTED", "Connection Accepted",
                        "You are now connected with " + displayName + " and can split expenses.", now);
            }
            insertAuditTx(db, "CONNECTION", connectionId, "STATUS_CHANGE", "NewStatus=" + newStatus, now);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void deleteConnection(long connectionId, String displayName) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            db.delete("connections", "id = ?", new String[]{String.valueOf(connectionId)});
            db.delete("split_group_members", "member_key = ?", new String[]{"CONN_" + connectionId});
            insertAuditTx(db, "CONNECTION", connectionId, "DELETE", "Removed " + displayName, now);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized List<Connection> getConnections(String statusFilter, String searchQuery) {
        List<Connection> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        if (statusFilter != null && !statusFilter.isEmpty()) {
            where.append(" AND status = ?");
            args.add(statusFilter);
        }
        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            String q = "%" + searchQuery.trim().toLowerCase(Locale.US) + "%";
            where.append(" AND (LOWER(display_name) LIKE ? OR LOWER(handle) LIKE ? OR LOWER(phone) LIKE ?)");
            args.add(q);
            args.add(q);
            args.add(q);
        }
        try (Cursor c = db.query("connections", null, where.toString(),
                args.toArray(new String[0]), null, null, "display_name ASC")) {
            while (c.moveToNext()) {
                list.add(new Connection(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("display_name")),
                        c.getString(c.getColumnIndexOrThrow("handle")),
                        c.getString(c.getColumnIndexOrThrow("phone")),
                        c.getString(c.getColumnIndexOrThrow("status")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                ));
            }
        }
        return list;
    }

    // ---- Groups ----

    public synchronized long createGroup(String name, String tag, List<Connection> members) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name.trim());
            cv.put("tag", tag != null && !tag.trim().isEmpty() ? tag.trim() : "Friends");
            cv.put("created_at", now);
            long groupId = db.insert("split_groups", null, cv);

            // Creator is always included.
            insertGroupMemberTx(db, groupId, ME_KEY, ME_NAME);
            if (members != null) {
                for (Connection conn : members) {
                    insertGroupMemberTx(db, groupId, conn.personKey(), conn.displayName);
                }
            }
            insertNotificationTx(db, "GROUP", "Group Created",
                    "Group \"" + name.trim() + "\" created with " + (1 + (members != null ? members.size() : 0)) + " members.", now);
            insertAuditTx(db, "GROUP", groupId, "CREATE", name.trim(), now);
            db.setTransactionSuccessful();
            return groupId;
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void updateGroupName(long groupId, String newName) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("name", newName.trim());
        db.update("split_groups", cv, "id = ?", new String[]{String.valueOf(groupId)});
        insertAuditTx(db, "GROUP", groupId, "RENAME", newName.trim(), System.currentTimeMillis());
    }

    public synchronized void deleteGroup(long groupId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("split_group_members", "group_id = ?", new String[]{String.valueOf(groupId)});
            db.delete("split_groups", "id = ?", new String[]{String.valueOf(groupId)});
            insertAuditTx(db, "GROUP", groupId, "DELETE", "Deleted group", System.currentTimeMillis());
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void addMemberToGroup(long groupId, Connection conn) {
        SQLiteDatabase db = getWritableDatabase();
        insertGroupMemberTx(db, groupId, conn.personKey(), conn.displayName);
        insertNotificationTx(db, "GROUP_INVITE", "Group Member Added",
                conn.displayName + " added to group.", System.currentTimeMillis());
    }

    public synchronized void removeMemberFromGroup(long groupId, String memberKey) {
        if (ME_KEY.equals(memberKey)) return;
        getWritableDatabase().delete("split_group_members",
                "group_id = ? AND member_key = ?", new String[]{String.valueOf(groupId), memberKey});
    }

    public synchronized List<SplitGroup> getGroups() {
        List<SplitGroup> groups = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("split_groups", null, null, null, null, null, "created_at DESC")) {
            while (c.moveToNext()) {
                SplitGroup g = new SplitGroup(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getString(c.getColumnIndexOrThrow("tag")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                );
                g.memberCount = countRows(db, "split_group_members", "group_id = ?", new String[]{String.valueOf(g.id)});
                g.totalSharedPaise = sumColumn(db, "split_expenses", "total_paise", "group_id = ?", new String[]{String.valueOf(g.id)});
                groups.add(g);
            }
        }
        return groups;
    }

    public synchronized List<String[]> getGroupMembers(long groupId) {
        List<String[]> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("split_group_members", new String[]{"member_key", "member_name"},
                "group_id = ?", new String[]{String.valueOf(groupId)}, null, null, "member_name ASC")) {
            while (c.moveToNext()) {
                list.add(new String[]{c.getString(0), c.getString(1)});
            }
        }
        return list;
    }

    // ---- Create Split (Atomic Transaction) ----

    public synchronized long createSplitAtomic(
            String clientRef, String title, long totalPaise, String category,
            String description, long dateMillis, long groupId, String groupName,
            SplitMethod method, List<ParticipantInput> participants
    ) {
        if (totalPaise <= 0 || participants == null || participants.isEmpty()) {
            throw new IllegalArgumentException("Invalid split expense data");
        }
        long sumShare = 0L;
        long sumPaid = 0L;
        long myPaid = 0L;
        long myShare = 0L;
        for (ParticipantInput p : participants) {
            sumShare += p.sharePaise;
            sumPaid += p.paidPaise;
            if (ME_KEY.equals(p.personKey)) {
                myPaid += p.paidPaise;
                myShare += p.sharePaise;
            }
        }
        if (sumShare != totalPaise || sumPaid != totalPaise) {
            throw new IllegalArgumentException("Split shares and payer contributions must both equal the total amount");
        }

        SplitCalculator.TransactionImpact impact = SplitCalculator.computeTransactionImpact(myPaid, myShare);
        String status = (impact.recoverablePaise == 0 && impact.outstandingPaise == 0) ? "SETTLED" : "PENDING";

        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("client_ref", clientRef);
            cv.put("title", title.trim());
            cv.put("total_paise", totalPaise);
            cv.put("category", category);
            cv.put("description", description != null ? description.trim() : "");
            cv.put("date_millis", dateMillis);
            cv.put("group_id", groupId);
            cv.put("group_name", groupName != null ? groupName : "");
            cv.put("split_method", method.getCode());
            cv.put("my_paid_paise", impact.actualPaidPaise);
            cv.put("my_share_paise", impact.mySharePaise);
            cv.put("recoverable_paise", impact.recoverablePaise);
            cv.put("outstanding_paise", impact.outstandingPaise);
            cv.put("status", status);
            cv.put("created_at", now);

            long expenseId = db.insertWithOnConflict("split_expenses", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            if (expenseId == -1) {
                return -1L; // duplicate prevented
            }

            for (ParticipantInput p : participants) {
                ContentValues pcv = new ContentValues();
                pcv.put("expense_id", expenseId);
                pcv.put("person_key", p.personKey);
                pcv.put("person_name", p.personName);
                pcv.put("share_paise", p.sharePaise);
                pcv.put("paid_paise", p.paidPaise);
                db.insert("split_participants", null, pcv);
            }

            insertNotificationTx(db, "NEW_SPLIT", "New Split: " + title.trim(),
                    "Total ₹" + formatPaise(totalPaise) + " · Your share ₹" + formatPaise(myShare)
                            + " · " + method.getLabel(), now);
            insertAuditTx(db, "SPLIT", expenseId, "CREATE",
                    title.trim() + " total=" + totalPaise + " myPaid=" + myPaid + " myShare=" + myShare, now);

            db.setTransactionSuccessful();
            return expenseId;
        } finally {
            db.endTransaction();
        }
    }

    public synchronized List<SplitExpense> getExpenses(String filter) {
        List<SplitExpense> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String where = null;
        if ("YOU_OWE".equals(filter)) {
            where = "outstanding_paise > 0";
        } else if ("OTHERS_OWE".equals(filter)) {
            where = "recoverable_paise > 0";
        } else if ("PENDING".equals(filter)) {
            where = "status = 'PENDING'";
        } else if ("SETTLED".equals(filter)) {
            where = "status = 'SETTLED'";
        }

        try (Cursor c = db.query("split_expenses", null, where, null, null, null, "date_millis DESC, id DESC")) {
            while (c.moveToNext()) {
                long id = c.getLong(c.getColumnIndexOrThrow("id"));
                int partCount = countRows(db, "split_participants", "expense_id = ?", new String[]{String.valueOf(id)});
                String paidBy = getPaidBySummary(db, id);
                list.add(new SplitExpense(
                        id,
                        c.getString(c.getColumnIndexOrThrow("client_ref")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getLong(c.getColumnIndexOrThrow("total_paise")),
                        c.getString(c.getColumnIndexOrThrow("category")),
                        c.getString(c.getColumnIndexOrThrow("description")),
                        c.getLong(c.getColumnIndexOrThrow("date_millis")),
                        c.getLong(c.getColumnIndexOrThrow("group_id")),
                        c.getString(c.getColumnIndexOrThrow("group_name")),
                        SplitMethod.fromCode(c.getString(c.getColumnIndexOrThrow("split_method"))),
                        c.getLong(c.getColumnIndexOrThrow("my_paid_paise")),
                        c.getLong(c.getColumnIndexOrThrow("my_share_paise")),
                        c.getLong(c.getColumnIndexOrThrow("recoverable_paise")),
                        c.getLong(c.getColumnIndexOrThrow("outstanding_paise")),
                        c.getString(c.getColumnIndexOrThrow("status")),
                        partCount,
                        paidBy
                ));
            }
        }
        return list;
    }

    public synchronized List<ParticipantInput> getParticipants(long expenseId) {
        List<ParticipantInput> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("split_participants", null, "expense_id = ?",
                new String[]{String.valueOf(expenseId)}, null, null, "id ASC")) {
            while (c.moveToNext()) {
                list.add(new ParticipantInput(
                        c.getString(c.getColumnIndexOrThrow("person_key")),
                        c.getString(c.getColumnIndexOrThrow("person_name")),
                        c.getLong(c.getColumnIndexOrThrow("share_paise")),
                        c.getLong(c.getColumnIndexOrThrow("paid_paise"))
                ));
            }
        }
        return list;
    }

    // ---- Smart Net Balances ----

    /**
     * Computes exact net balance per connected user from all split expenses minus CONFIRMED settlements.
     * Unconfirmed (AWAITING_CONFIRMATION) settlements do NOT reduce balances yet!
     */
    public synchronized List<PersonBalance> getNetBalances() {
        SQLiteDatabase db = getReadableDatabase();
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Long> net = new LinkedHashMap<>();

        // From each expense: calculate each participant's net vs me.
        try (Cursor ec = db.query("split_expenses", new String[]{"id", "my_paid_paise", "my_share_paise"},
                null, null, null, null, null)) {
            while (ec.moveToNext()) {
                long expId = ec.getLong(0);
                long myNet = ec.getLong(1) - ec.getLong(2); // + I overpaid (others owe me), - I owe others
                if (myNet == 0) continue;

                List<ParticipantInput> others = new ArrayList<>();
                long totalOtherAbs = 0L;
                try (Cursor pc = db.query("split_participants", null, "expense_id = ? AND person_key != ?",
                        new String[]{String.valueOf(expId), ME_KEY}, null, null, null)) {
                    while (pc.moveToNext()) {
                        String key = pc.getString(pc.getColumnIndexOrThrow("person_key"));
                        String name = pc.getString(pc.getColumnIndexOrThrow("person_name"));
                        long share = pc.getLong(pc.getColumnIndexOrThrow("share_paise"));
                        long paid = pc.getLong(pc.getColumnIndexOrThrow("paid_paise"));
                        names.put(key, name);
                        long pNet = share - paid; // + person owes pool, - person paid pool
                        if ((myNet > 0 && pNet > 0) || (myNet < 0 && pNet < 0)) {
                            others.add(new ParticipantInput(key, name, share, paid));
                            totalOtherAbs += Math.abs(pNet);
                        }
                    }
                }
                if (totalOtherAbs > 0) {
                    long remaining = Math.abs(myNet);
                    for (int i = 0; i < others.size(); i++) {
                        ParticipantInput p = others.get(i);
                        long pAbs = Math.abs(p.sharePaise - p.paidPaise);
                        long alloc = (i == others.size() - 1) ? remaining : Math.round((Math.abs(myNet) * (double) pAbs) / totalOtherAbs);
                        remaining -= alloc;
                        long signed = myNet > 0 ? alloc : -alloc;
                        net.put(p.personKey, net.getOrDefault(p.personKey, 0L) + signed);
                    }
                }
            }
        }

        // Subtract ONLY CONFIRMED settlements (never unconfirmed requests!).
        try (Cursor sc = db.query("settlements", null, "status = ?",
                new String[]{SETTLE_CONFIRMED}, null, null, null)) {
            while (sc.moveToNext()) {
                String key = sc.getString(sc.getColumnIndexOrThrow("person_key"));
                String name = sc.getString(sc.getColumnIndexOrThrow("person_name"));
                long amt = sc.getLong(sc.getColumnIndexOrThrow("amount_paise"));
                String dir = sc.getString(sc.getColumnIndexOrThrow("direction"));
                names.put(key, name);
                if (DIR_THEY_PAID.equals(dir)) {
                    // They paid me -> reduces what they owe me.
                    net.put(key, net.getOrDefault(key, 0L) - amt);
                } else {
                    // I paid them -> reduces what I owe them.
                    net.put(key, net.getOrDefault(key, 0L) + amt);
                }
            }
        }

        List<PersonBalance> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : net.entrySet()) {
            if (e.getValue() != 0) {
                out.add(new PersonBalance(e.getKey(), names.getOrDefault(e.getKey(), e.getKey()), e.getValue()));
            }
        }
        return out;
    }

    // ---- Two-Step Settlements ----

    public synchronized long createSettlementRequest(
            String clientRef, String personKey, String personName,
            long amountPaise, String direction, String note
    ) {
        if (amountPaise <= 0) throw new IllegalArgumentException("Settlement amount must be greater than ₹0");
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("client_ref", clientRef);
            cv.put("person_key", personKey);
            cv.put("person_name", personName);
            cv.put("amount_paise", amountPaise);
            cv.put("direction", direction);
            cv.put("status", SETTLE_AWAITING);
            cv.put("note", note != null ? note.trim() : "");
            cv.put("created_at", now);
            cv.put("confirmed_at", 0L);

            long id = db.insertWithOnConflict("settlements", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
            if (id != -1) {
                insertNotificationTx(db, "SETTLEMENT_REQUEST",
                        "Settlement Pending Confirmation",
                        "₹" + formatPaise(amountPaise) + " with " + personName + " awaiting receipt confirmation.", now);
                insertAuditTx(db, "SETTLEMENT", id, "REQUEST",
                        direction + " amount=" + amountPaise + " person=" + personName, now);
            }
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    public synchronized void confirmSettlement(long settlementId, boolean confirm) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        String newStatus = confirm ? SETTLE_CONFIRMED : SETTLE_REJECTED;
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("status", newStatus);
            cv.put("confirmed_at", now);
            db.update("settlements", cv, "id = ?", new String[]{String.valueOf(settlementId)});

            insertNotificationTx(db, confirm ? "SETTLEMENT_CONFIRMED" : "SETTLEMENT_REJECTED",
                    confirm ? "Settlement Confirmed" : "Settlement Rejected",
                    "Settlement #" + settlementId + (confirm ? " confirmed. Balance updated (not counted as income)." : " was rejected."), now);
            insertAuditTx(db, "SETTLEMENT", settlementId, newStatus, "ConfirmedByRecipient=" + confirm, now);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public synchronized List<Settlement> getSettlements() {
        List<Settlement> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("settlements", null, null, null, null, null, "created_at DESC, id DESC")) {
            while (c.moveToNext()) {
                list.add(new Settlement(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("client_ref")),
                        c.getString(c.getColumnIndexOrThrow("person_key")),
                        c.getString(c.getColumnIndexOrThrow("person_name")),
                        c.getLong(c.getColumnIndexOrThrow("amount_paise")),
                        c.getString(c.getColumnIndexOrThrow("direction")),
                        c.getString(c.getColumnIndexOrThrow("status")),
                        c.getString(c.getColumnIndexOrThrow("note")),
                        c.getLong(c.getColumnIndexOrThrow("created_at")),
                        c.getLong(c.getColumnIndexOrThrow("confirmed_at"))
                ));
            }
        }
        return list;
    }

    // ---- Recurring Splits ----

    public synchronized long createRecurringSplit(String title, long amountPaise, String category,
                                                  String frequency, long nextDueMillis, long groupId) {
        ContentValues cv = new ContentValues();
        cv.put("title", title.trim());
        cv.put("amount_paise", amountPaise);
        cv.put("category", category);
        cv.put("frequency", frequency);
        cv.put("next_due_millis", nextDueMillis);
        cv.put("group_id", groupId);
        cv.put("active", 1);
        long id = getWritableDatabase().insert("recurring_splits", null, cv);
        insertAuditTx(getWritableDatabase(), "RECURRING", id, "CREATE", title + " " + frequency, System.currentTimeMillis());
        return id;
    }

    public synchronized void toggleRecurring(long id, boolean active) {
        ContentValues cv = new ContentValues();
        cv.put("active", active ? 1 : 0);
        getWritableDatabase().update("recurring_splits", cv, "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized void deleteRecurring(long id) {
        getWritableDatabase().delete("recurring_splits", "id = ?", new String[]{String.valueOf(id)});
    }

    public synchronized List<RecurringSplit> getRecurringSplits() {
        List<RecurringSplit> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("recurring_splits", null, null, null, null, null, "next_due_millis ASC")) {
            while (c.moveToNext()) {
                list.add(new RecurringSplit(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getLong(c.getColumnIndexOrThrow("amount_paise")),
                        c.getString(c.getColumnIndexOrThrow("category")),
                        c.getString(c.getColumnIndexOrThrow("frequency")),
                        c.getLong(c.getColumnIndexOrThrow("next_due_millis")),
                        c.getLong(c.getColumnIndexOrThrow("group_id")),
                        c.getInt(c.getColumnIndexOrThrow("active")) == 1
                ));
            }
        }
        return list;
    }

    // ---- Notifications ----

    public synchronized List<SplitNotification> getNotifications() {
        List<SplitNotification> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query("split_notifications", null, null, null, null, null, "created_at DESC, id DESC")) {
            while (c.moveToNext()) {
                list.add(new SplitNotification(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("type")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getString(c.getColumnIndexOrThrow("message")),
                        c.getLong(c.getColumnIndexOrThrow("created_at")),
                        c.getInt(c.getColumnIndexOrThrow("is_read")) == 1
                ));
            }
        }
        return list;
    }

    public synchronized void markAllNotificationsRead() {
        ContentValues cv = new ContentValues();
        cv.put("is_read", 1);
        getWritableDatabase().update("split_notifications", cv, null, null);
    }

    // ---- Dashboard & Analytics ----

    public synchronized DashboardSummary getDashboardSummary() {
        DashboardSummary s = new DashboardSummary();
        SQLiteDatabase db = getReadableDatabase();
        s.totalSharedPaise = sumColumn(db, "split_expenses", "total_paise", null, null);
        s.totalMyNetExpensePaise = sumColumn(db, "split_expenses", "my_share_paise", null, null);
        s.pendingSettlementsCount = countRows(db, "settlements", "status = ?", new String[]{SETTLE_AWAITING});
        s.unreadNotificationsCount = countRows(db, "split_notifications", "is_read = 0", null);

        for (PersonBalance b : getNetBalances()) {
            if (b.netPaise > 0) {
                s.totalOwedToMePaise += b.netPaise;
            } else {
                s.totalIOwePaise += -b.netPaise;
            }
        }
        return s;
    }

    public synchronized Map<String, Long> getCategoryTotals() {
        Map<String, Long> map = new LinkedHashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT category, SUM(total_paise) FROM split_expenses GROUP BY category ORDER BY SUM(total_paise) DESC",
                null)) {
            while (c.moveToNext()) {
                map.put(c.getString(0), c.getLong(1));
            }
        }
        return map;
    }

    public synchronized Map<String, Long> getGroupTotals() {
        Map<String, Long> map = new LinkedHashMap<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT CASE WHEN group_name IS NULL OR group_name = '' THEN 'Individual' ELSE group_name END, "
                        + "SUM(total_paise) FROM split_expenses GROUP BY 1 ORDER BY SUM(total_paise) DESC",
                null)) {
            while (c.moveToNext()) {
                map.put(c.getString(0), c.getLong(1));
            }
        }
        return map;
    }

    public synchronized List<String> getRecentAuditEntries(long limit) {
        List<String> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("split_audit_log", null, null, null, null, null,
                "created_at DESC", String.valueOf(limit))) {
            while (c.moveToNext()) {
                list.add(c.getString(c.getColumnIndexOrThrow("entity_type"))
                        + " · " + c.getString(c.getColumnIndexOrThrow("action"))
                        + ": " + c.getString(c.getColumnIndexOrThrow("details")));
            }
        }
        return list;
    }

    // ---- Internal helpers ----

    private void insertGroupMemberTx(SQLiteDatabase db, long groupId, String key, String name) {
        ContentValues mcv = new ContentValues();
        mcv.put("group_id", groupId);
        mcv.put("member_key", key);
        mcv.put("member_name", name);
        db.insertWithOnConflict("split_group_members", null, mcv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void insertNotificationTx(SQLiteDatabase db, String type, String title, String message, long now) {
        ContentValues ncv = new ContentValues();
        ncv.put("type", type);
        ncv.put("title", title);
        ncv.put("message", message);
        ncv.put("created_at", now);
        ncv.put("is_read", 0);
        db.insert("split_notifications", null, ncv);
    }

    private void insertAuditTx(SQLiteDatabase db, String entityType, long entityId, String action, String details, long now) {
        ContentValues acv = new ContentValues();
        acv.put("entity_type", entityType);
        acv.put("entity_id", entityId);
        acv.put("action", action);
        acv.put("details", details != null ? details : "");
        acv.put("created_at", now);
        db.insert("split_audit_log", null, acv);
    }

    private String getPaidBySummary(SQLiteDatabase db, long expenseId) {
        List<String> payers = new ArrayList<>();
        try (Cursor c = db.query("split_participants", new String[]{"person_name", "paid_paise"},
                "expense_id = ? AND paid_paise > 0", new String[]{String.valueOf(expenseId)}, null, null, "paid_paise DESC")) {
            while (c.moveToNext()) {
                payers.add(c.getString(0));
            }
        }
        if (payers.isEmpty()) return "Unknown";
        if (payers.size() == 1) return payers.get(0);
        return payers.size() + " payers";
    }

    private int countRows(SQLiteDatabase db, String table, String where, String[] args) {
        String sql = "SELECT COUNT(*) FROM " + table + (where != null ? " WHERE " + where : "");
        try (Cursor c = db.rawQuery(sql, args)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    private long sumColumn(SQLiteDatabase db, String table, String col, String where, String[] args) {
        String sql = "SELECT COALESCE(SUM(" + col + "), 0) FROM " + table + (where != null ? " WHERE " + where : "");
        try (Cursor c = db.rawQuery(sql, args)) {
            return c.moveToFirst() ? c.getLong(0) : 0L;
        }
    }

    private String formatPaise(long paise) {
        return String.format(Locale.US, "%.2f", paise / 100.0);
    }
}

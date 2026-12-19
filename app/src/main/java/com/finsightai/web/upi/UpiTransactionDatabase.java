package com.finsightai.web.upi;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Local SQLite store for UPI payment attempts and app-reported responses.
 * Enforces UNIQUE(client_txn_ref) so duplicate entries are prevented even across
 * rapid taps, retries, or app-switch lifecycle restarts.
 */
public class UpiTransactionDatabase extends SQLiteOpenHelper {

    private static final String DB_NAME = "finsight_upi_transactions.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE = "upi_transactions";
    private static final String COL_ID = "id";
    private static final String COL_CLIENT_TXN_REF = "client_txn_ref";
    private static final String COL_RECIPIENT_NAME = "recipient_name";
    private static final String COL_RECIPIENT_UPI_ID = "recipient_upi_id";
    private static final String COL_AMOUNT_INR = "amount_inr";
    private static final String COL_CATEGORY = "category";
    private static final String COL_DESCRIPTION = "description";
    private static final String COL_PAYMENT_METHOD = "payment_method";
    private static final String COL_PACKAGE_NAME = "package_name";
    private static final String COL_STATUS = "status";
    private static final String COL_UPI_TXN_ID = "upi_txn_id";
    private static final String COL_APPROVAL_REF = "approval_ref_no";
    private static final String COL_RESPONSE_CODE = "response_code";
    private static final String COL_RAW_RESPONSE = "raw_response";
    private static final String COL_CREATED_AT = "created_at_millis";
    private static final String COL_UPDATED_AT = "updated_at_millis";
    private static final String COL_SYNCED = "synced_to_backend";

    private static volatile UpiTransactionDatabase instance;

    public static UpiTransactionDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (UpiTransactionDatabase.class) {
                if (instance == null) {
                    instance = new UpiTransactionDatabase(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private UpiTransactionDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createSql = "CREATE TABLE " + TABLE + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_CLIENT_TXN_REF + " TEXT NOT NULL UNIQUE, "
                + COL_RECIPIENT_NAME + " TEXT, "
                + COL_RECIPIENT_UPI_ID + " TEXT, "
                + COL_AMOUNT_INR + " REAL NOT NULL, "
                + COL_CATEGORY + " TEXT NOT NULL, "
                + COL_DESCRIPTION + " TEXT, "
                + COL_PAYMENT_METHOD + " TEXT NOT NULL, "
                + COL_PACKAGE_NAME + " TEXT NOT NULL, "
                + COL_STATUS + " TEXT NOT NULL, "
                + COL_UPI_TXN_ID + " TEXT, "
                + COL_APPROVAL_REF + " TEXT, "
                + COL_RESPONSE_CODE + " TEXT, "
                + COL_RAW_RESPONSE + " TEXT, "
                + COL_CREATED_AT + " INTEGER NOT NULL, "
                + COL_UPDATED_AT + " INTEGER NOT NULL, "
                + COL_SYNCED + " INTEGER NOT NULL DEFAULT 0"
                + ")";
        db.execSQL(createSql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Keep schema migrations safe & additive when DB_VERSION increases.
    }

    /**
     * Inserts a transaction if client_txn_ref does not already exist.
     *
     * @return true if a new row was inserted, false if it was skipped as a duplicate.
     */
    public synchronized boolean insertIfNotDuplicate(UpiTransaction tx) {
        if (tx == null || tx.getClientTxnRef() == null || tx.getClientTxnRef().trim().isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getWritableDatabase();

        // Also guard against saving the same non-empty UPI txnId twice for a different attempt.
        if (!tx.getUpiTxnId().isEmpty() && existsByUpiTxnId(db, tx.getUpiTxnId())) {
            return false;
        }

        ContentValues values = new ContentValues();
        values.put(COL_CLIENT_TXN_REF, tx.getClientTxnRef());
        values.put(COL_RECIPIENT_NAME, tx.getRecipientName());
        values.put(COL_RECIPIENT_UPI_ID, tx.getRecipientUpiId());
        values.put(COL_AMOUNT_INR, tx.getAmountInr());
        values.put(COL_CATEGORY, tx.getCategory());
        values.put(COL_DESCRIPTION, tx.getDescription());
        values.put(COL_PAYMENT_METHOD, tx.getPaymentMethod());
        values.put(COL_PACKAGE_NAME, tx.getPackageName());
        values.put(COL_STATUS, tx.getStatus().getCode());
        values.put(COL_UPI_TXN_ID, tx.getUpiTxnId());
        values.put(COL_APPROVAL_REF, tx.getApprovalRefNo());
        values.put(COL_RESPONSE_CODE, tx.getResponseCode());
        values.put(COL_RAW_RESPONSE, tx.getRawResponse());
        values.put(COL_CREATED_AT, tx.getCreatedAtMillis());
        values.put(COL_UPDATED_AT, tx.getUpdatedAtMillis());
        values.put(COL_SYNCED, tx.isSyncedToBackend() ? 1 : 0);

        long rowId = db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE);
        if (rowId != -1) {
            tx.setId(rowId);
            return true;
        }
        return false;
    }

    public synchronized boolean existsByClientRef(String clientTxnRef) {
        if (clientTxnRef == null || clientTxnRef.trim().isEmpty()) return false;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                TABLE,
                new String[]{COL_ID},
                COL_CLIENT_TXN_REF + " = ?",
                new String[]{clientTxnRef.trim()},
                null, null, null, "1"
        )) {
            return c.moveToFirst();
        }
    }

    private boolean existsByUpiTxnId(SQLiteDatabase db, String upiTxnId) {
        try (Cursor c = db.query(
                TABLE,
                new String[]{COL_ID},
                COL_UPI_TXN_ID + " = ?",
                new String[]{upiTxnId.trim()},
                null, null, null, "1"
        )) {
            return c.moveToFirst();
        }
    }

    public synchronized List<UpiTransaction> getAllTransactions() {
        List<UpiTransaction> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, null, null, null, null, null, COL_CREATED_AT + " DESC")) {
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
        }
        return list;
    }

    private UpiTransaction readRow(Cursor c) {
        return new UpiTransaction(
                c.getLong(c.getColumnIndexOrThrow(COL_ID)),
                c.getString(c.getColumnIndexOrThrow(COL_CLIENT_TXN_REF)),
                c.getString(c.getColumnIndexOrThrow(COL_RECIPIENT_NAME)),
                c.getString(c.getColumnIndexOrThrow(COL_RECIPIENT_UPI_ID)),
                c.getDouble(c.getColumnIndexOrThrow(COL_AMOUNT_INR)),
                c.getString(c.getColumnIndexOrThrow(COL_CATEGORY)),
                c.getString(c.getColumnIndexOrThrow(COL_DESCRIPTION)),
                c.getString(c.getColumnIndexOrThrow(COL_PAYMENT_METHOD)),
                c.getString(c.getColumnIndexOrThrow(COL_PACKAGE_NAME)),
                PaymentStatus.fromCode(c.getString(c.getColumnIndexOrThrow(COL_STATUS))),
                c.getString(c.getColumnIndexOrThrow(COL_UPI_TXN_ID)),
                c.getString(c.getColumnIndexOrThrow(COL_APPROVAL_REF)),
                c.getString(c.getColumnIndexOrThrow(COL_RESPONSE_CODE)),
                c.getString(c.getColumnIndexOrThrow(COL_RAW_RESPONSE)),
                c.getLong(c.getColumnIndexOrThrow(COL_CREATED_AT)),
                c.getLong(c.getColumnIndexOrThrow(COL_UPDATED_AT)),
                c.getInt(c.getColumnIndexOrThrow(COL_SYNCED)) == 1
        );
    }
}

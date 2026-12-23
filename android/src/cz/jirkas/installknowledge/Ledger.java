package cz.jirkas.installknowledge;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.*;
import java.util.UUID;

final class Ledger extends SQLiteOpenHelper {
    private static final long DAYS_90 = 90L * 86400000;
    Ledger(Context context) { super(context, "reading.db", null, 2); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE marks(scope TEXT, article TEXT, state TEXT NOT NULL, PRIMARY KEY(scope,article))");
        db.execSQL("CREATE TABLE events(seq INTEGER PRIMARY KEY, ts INTEGER, scope TEXT, session TEXT, article TEXT, kind TEXT, tag TEXT, visible INTEGER, active INTEGER, held INTEGER, depth INTEGER, position INTEGER, uid TEXT)");
        db.execSQL("CREATE INDEX feed_time ON events(scope,ts)");
        db.execSQL("CREATE INDEX retention ON events(ts)");
        db.execSQL("CREATE UNIQUE INDEX delivery ON events(uid)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        if (oldV == 1) db.execSQL("ALTER TABLE events ADD COLUMN uid TEXT");
        db.execSQL("CREATE UNIQUE INDEX delivery ON events(uid)");
    }
    void prune() {
        SQLiteDatabase db = getWritableDatabase();
        db.delete("events", "ts < ?", new String[]{Long.toString(System.currentTimeMillis()-DAYS_90)});
        db.execSQL("DELETE FROM events WHERE seq <= (SELECT seq FROM events ORDER BY seq DESC LIMIT 1 OFFSET 50000)");
    }
    void clear(boolean legacy) { getWritableDatabase().delete("events",legacy?"uid IS NULL":"uid IS NOT NULL",null); }
    int count(boolean legacy) {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT count(*) FROM events WHERE uid IS "+(legacy?"NULL":"NOT NULL"),null)) {
            c.moveToFirst(); return c.getInt(0);
        }
    }
    void mark(String scope, String id, String json) throws JSONException {
        if (json.length()>512 || !id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}")) return;
        JSONObject data = new JSONObject(json);
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO marks VALUES(?,?,?)", new Object[]{scope,id,data.toString()});
    }
    JSONObject marks(String scope) throws JSONException {
        JSONObject out = new JSONObject();
        try(Cursor c = getReadableDatabase().rawQuery("SELECT article,state FROM marks WHERE scope=?", new String[]{scope})) {
            while(c.moveToNext()) out.put(c.getString(0), new JSONObject(c.getString(1)));
        }
        return out;
    }
    private static int bounded(JSONObject e, String key, int max) {
        return Math.min(max,Math.max(0,e.optInt(key,0)));
    }
    void record(String scope, String session, String event) throws JSONException {
        if (event.length() > 1024) return;
        JSONObject e = new JSONObject(event);
        String kind = e.getString("kind"), id = e.optString("id",""), tag = e.optString("tag","");
        if (!kind.matches("visit|time|hold|next|back|skip|menu|filter|select|detail|source|question|answer|recall|vote|heart|end|search|open|sync|resume")
                || !id.matches("[A-Za-z0-9._-]{0,96}") || tag.length()>160) return;
        getWritableDatabase().execSQL("INSERT INTO events(ts,scope,session,article,kind,tag,visible,active,held,depth,position,uid) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
            new Object[]{System.currentTimeMillis(),scope,session,id,kind,tag,bounded(e,"visible",86400000),
                bounded(e,"active",86400000),bounded(e,"held",86400000),bounded(e,"depth",100),bounded(e,"position",1000),UUID.randomUUID().toString()});
    }
    void migrate() {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try (Cursor c=db.rawQuery("SELECT seq FROM events WHERE uid IS NULL ORDER BY seq",null)) {
            while(c.moveToNext()) db.execSQL("UPDATE events SET uid=? WHERE seq=?",
                new Object[]{UUID.randomUUID().toString(),c.getLong(0)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    JSONArray batch() throws JSONException {
        JSONArray batch=new JSONArray();
        try (Cursor c=getReadableDatabase().rawQuery("SELECT * FROM events WHERE uid IS NOT NULL ORDER BY seq LIMIT 75",null)) {
            while(c.moveToNext()){
                JSONObject obj=new JSONObject();
                for(int i=1;i<c.getColumnCount();i++) {
                    if(c.getType(i)==Cursor.FIELD_TYPE_INTEGER) obj.put(c.getColumnName(i),c.getLong(i));
                    else obj.put(c.getColumnName(i),c.getString(i));
                }
                batch.put(obj);
            }
        }
        return batch;
    }
    void acknowledge(JSONArray batch) throws JSONException {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            for(int i=0;i<batch.length();i++)
                db.delete("events","uid=?",new String[]{batch.getJSONObject(i).getString("uid")});
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
}

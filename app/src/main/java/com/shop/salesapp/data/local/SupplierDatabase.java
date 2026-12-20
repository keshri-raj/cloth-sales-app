package com.shop.salesapp.data.local;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {SupplierRow.class}, version = 1, exportSchema = false)
abstract class SupplierDatabase extends RoomDatabase {
    abstract SupplierDao suppliers();
}

@Entity(tableName = "suppliers")
class SupplierRow {
    @PrimaryKey @NonNull public final String id;
    @NonNull public final String name;
    @NonNull public final String phone;
    public final double due;

    SupplierRow(@NonNull String id, @NonNull String name, @NonNull String phone, double due) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.due = due;
    }
}

@Dao
abstract class SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name COLLATE NOCASE")
    abstract List<SupplierRow> load();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract void upsert(List<SupplierRow> rows);

    @Query("DELETE FROM suppliers WHERE id = :id")
    abstract void remove(String id);

    @Query("DELETE FROM suppliers WHERE id NOT LIKE 'LOCAL-%'")
    abstract void clearSynced();

    @Transaction
    void replaceSynced(List<SupplierRow> rows) {
        clearSynced();
        upsert(rows);
    }

    @Transaction
    void resolve(String localId, SupplierRow remote) {
        upsert(java.util.Collections.singletonList(remote));
        remove(localId);
    }
}

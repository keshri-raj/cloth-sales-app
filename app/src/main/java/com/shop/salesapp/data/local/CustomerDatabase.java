package com.shop.salesapp.data.local;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import androidx.room.Transaction;
import java.util.List;

@Database(entities = {CustomerRow.class, CacheImport.class}, version = 1, exportSchema = false)
abstract class CustomerDatabase extends RoomDatabase {
    abstract CustomerDao customers();
}

@Entity(tableName = "customers")
class CustomerRow {
    @PrimaryKey @NonNull public final String normalizedPhone;
    @NonNull public final String customerId;
    @NonNull public final String name;
    @NonNull public final String phone;
    @NonNull public final String email;
    @NonNull public final String customerType;
    public final int sortPosition;

    CustomerRow(@NonNull String normalizedPhone, @NonNull String customerId,
            @NonNull String name, @NonNull String phone, @NonNull String email,
            @NonNull String customerType, int sortPosition) {
        this.normalizedPhone = normalizedPhone;
        this.customerId = customerId;
        this.name = name;
        this.phone = phone;
        this.email = email;
        this.customerType = customerType;
        this.sortPosition = sortPosition;
    }
}

@Entity(tableName = "cache_imports")
class CacheImport {
    @PrimaryKey @NonNull public final String name;

    CacheImport(@NonNull String name) {
        this.name = name;
    }
}

@Dao
abstract class CustomerDao {
    @Query("SELECT * FROM customers ORDER BY sortPosition")
    abstract List<CustomerRow> load();

    @Query("DELETE FROM customers")
    abstract void clear();

    @Insert
    abstract void insert(List<CustomerRow> rows);

    @Query("SELECT EXISTS(SELECT 1 FROM cache_imports WHERE name = 'customers')")
    abstract boolean imported();

    @Insert
    abstract void markImported(CacheImport entry);

    @Transaction
    void replace(List<CustomerRow> rows) {
        clear();
        insert(rows);
        if (!imported()) markImported(new CacheImport("customers"));
    }
}

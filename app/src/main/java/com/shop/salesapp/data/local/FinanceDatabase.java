package com.shop.salesapp.data.local;

import androidx.annotation.NonNull;
import androidx.room.*;
import java.util.List;

@Database(entities = {FinanceRow.class}, version = 1, exportSchema = false)
abstract class FinanceDatabase extends RoomDatabase {
    abstract FinanceDao entries();
}

@Entity(tableName = "finance_entries")
class FinanceRow {
    @PrimaryKey @NonNull public final String id;
    @NonNull public final String date, type, category, method, description, reference;
    public final double amount, paid, due, cash, bank, unallocated;
    public final int sortPosition;

    FinanceRow(@NonNull String id, @NonNull String date, @NonNull String type, @NonNull String category,
            double amount, double paid, double due, @NonNull String method, @NonNull String description,
            @NonNull String reference, double cash, double bank, double unallocated, int sortPosition) {
        this.id = id; this.date = date; this.type = type; this.category = category;
        this.amount = amount; this.paid = paid; this.due = due;
        this.method = method; this.description = description; this.reference = reference;
        this.cash = cash; this.bank = bank; this.unallocated = unallocated; this.sortPosition = sortPosition;
    }
}

@Dao
abstract class FinanceDao {
    @Query("SELECT * FROM finance_entries ORDER BY sortPosition")
    abstract List<FinanceRow> load();

    @Insert
    abstract void insert(List<FinanceRow> rows);

    @Query("DELETE FROM finance_entries")
    abstract void clear();

    @Transaction
    void replace(List<FinanceRow> rows) {
        clear();
        insert(rows);
    }
}

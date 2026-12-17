package com.shop.salesapp.data.local;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import androidx.room.Transaction;
import java.util.List;

@Database(entities = {BillRow.class, BillItemRow.class, BillTenderRow.class, CacheImport.class},
        version = 1, exportSchema = false)
abstract class BillDatabase extends RoomDatabase {
    abstract BillDao bills();
}

@Entity(tableName = "bills", primaryKeys = {"number"})
class BillRow {
    @NonNull public final String number;
    @NonNull public final String date;
    @NonNull public final String customerName;
    @NonNull public final String phone;
    public final int total;
    @NonNull public final String paymentMode;
    @NonNull public final String pdfUrl;
    public final int paid;
    public final int due;
    public final boolean isVoided;
    public final int subtotal;
    public final int discount;
    public final int miscellaneousExtra;
    public final int returnedAmount;
    public final int storeCreditIssued;
    public final int sortPosition;

    BillRow(@NonNull String number,
            @NonNull String date,
            @NonNull String customerName,
            @NonNull String phone,
            int total,
            @NonNull String paymentMode,
            @NonNull String pdfUrl,
            int paid,
            int due,
            boolean isVoided,
            int subtotal,
            int discount,
            int miscellaneousExtra,
            int returnedAmount,
            int storeCreditIssued,
            int sortPosition) {
        this.number = number;
        this.date = date;
        this.customerName = customerName;
        this.phone = phone;
        this.total = total;
        this.paymentMode = paymentMode;
        this.pdfUrl = pdfUrl;
        this.paid = paid;
        this.due = due;
        this.isVoided = isVoided;
        this.subtotal = subtotal;
        this.discount = discount;
        this.miscellaneousExtra = miscellaneousExtra;
        this.returnedAmount = returnedAmount;
        this.storeCreditIssued = storeCreditIssued;
        this.sortPosition = sortPosition;
    }
}

@Entity(tableName = "bill_items", primaryKeys = {"invoiceNumber", "position"}, foreignKeys = @ForeignKey(entity = BillRow.class, parentColumns = "number", childColumns = "invoiceNumber", onDelete = ForeignKey.CASCADE))
class BillItemRow {
    @NonNull public final String invoiceNumber;
    public final int position;
    @NonNull public final String sku;
    @NonNull public final String name;
    @NonNull public final String category;
    public final double quantity;
    public final int unitPrice;
    public final int discount;
    public final int lineTotal;
    public final boolean voided;
    public final boolean fractionalQuantity;
    @NonNull public final String unit;
    public final double measureQuantity;
    @NonNull public final String pricingUnit;
    public final int lineId;
    public final double returnedQuantity;
    public final double returnedMeasureQuantity;
    public final int returnedAmount;

    BillItemRow(@NonNull String invoiceNumber,
            int position,
            @NonNull String sku,
            @NonNull String name,
            @NonNull String category,
            double quantity,
            int unitPrice,
            int discount,
            int lineTotal,
            boolean voided,
            boolean fractionalQuantity,
            @NonNull String unit,
            double measureQuantity,
            @NonNull String pricingUnit,
            int lineId,
            double returnedQuantity,
            double returnedMeasureQuantity,
            int returnedAmount) {
        this.invoiceNumber = invoiceNumber;
        this.position = position;
        this.sku = sku;
        this.name = name;
        this.category = category;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.discount = discount;
        this.lineTotal = lineTotal;
        this.voided = voided;
        this.fractionalQuantity = fractionalQuantity;
        this.unit = unit;
        this.measureQuantity = measureQuantity;
        this.pricingUnit = pricingUnit;
        this.lineId = lineId;
        this.returnedQuantity = returnedQuantity;
        this.returnedMeasureQuantity = returnedMeasureQuantity;
        this.returnedAmount = returnedAmount;
    }
}

@Entity(tableName = "bill_tenders", primaryKeys = {"invoiceNumber", "method"}, foreignKeys = @ForeignKey(entity = BillRow.class, parentColumns = "number", childColumns = "invoiceNumber", onDelete = ForeignKey.CASCADE))
class BillTenderRow {
    @NonNull public final String invoiceNumber;
    @NonNull public final String method;
    public final int amount;

    BillTenderRow(@NonNull String invoiceNumber,
            @NonNull String method,
            int amount) {
        this.invoiceNumber = invoiceNumber;
        this.method = method;
        this.amount = amount;
    }
}

@Dao
abstract class BillDao {
    @Query("SELECT * FROM bills ORDER BY sortPosition")
    abstract List<BillRow> headers();

    @Query("SELECT * FROM bill_items ORDER BY invoiceNumber, position")
    abstract List<BillItemRow> items();

    @Query("SELECT * FROM bill_tenders ORDER BY invoiceNumber, method")
    abstract List<BillTenderRow> tenders();

    @Query("DELETE FROM bills")
    abstract void clear();

    @Insert
    abstract void insertHeaders(List<BillRow> rows);

    @Insert
    abstract void insertItems(List<BillItemRow> rows);

    @Insert
    abstract void insertTenders(List<BillTenderRow> rows);

    @Query("SELECT EXISTS(SELECT 1 FROM cache_imports WHERE name = 'bills')")
    abstract boolean imported();

    @Insert
    abstract void markImported(CacheImport entry);

    @Transaction
    void replace(List<BillRow> headers, List<BillItemRow> items, List<BillTenderRow> tenders) {
        clear();
        insertHeaders(headers);
        insertItems(items);
        insertTenders(tenders);
        if (!imported()) markImported(new CacheImport("bills"));
    }
}

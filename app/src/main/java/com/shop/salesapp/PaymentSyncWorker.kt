package com.shop.salesapp

import android.content.Context
import androidx.work.WorkerParameters

/** Keeps payment jobs queued by earlier app versions runnable after the package move. */
class PaymentSyncWorker(context: Context, params: WorkerParameters) :
    com.shop.salesapp.sync.PaymentSyncWorker(context, params)

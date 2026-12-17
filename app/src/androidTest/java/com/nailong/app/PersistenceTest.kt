package com.nailong.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class PersistenceTest {
    @Test fun transactionAndBackupRoundTrip(){
        val context=ApplicationProvider.getApplicationContext<Context>()
        val db=Records(context)
        val before=db.load()
        try {
            val d=emptyData();val files=Files(context)
            val n=json("id" to uid(),"title" to "测试","body" to "笔记")
            n.setRows("attachments",listOf(files.add("test.txt",ByteArrayInputStream("nailong".toByteArray()))))
            d.upsert("notes",n);db.save(d)
            assertEquals("测试",db.load().arr("notes").single().named())
            val bytes=ByteArrayOutputStream();files.writeZip(db.load(),bytes)
            val restored=files.readZip(ByteArrayInputStream(bytes.toByteArray()))
            val a=restored.arr("notes").single().arr("attachments").single()
            assertEquals("nailong",files.file(a.str("key")).readText())
        }finally{db.save(before);db.close()}
    }
    @Test fun launchSmoke(){ActivityScenario.launch(MainActivity::class.java).use{scenario->scenario.onActivity{assertFalse(it.isFinishing)}}}
}

package com.coolapps.digital.alarm.clock.data.local

import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Database(entities = [AlarmData::class], version = 2)
@ColumnTypeConverters(RepeatDaysConverter::class)
abstract class AlarmDatabase : RoomDatabase() {
	abstract fun alarmDao(): AlarmDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
	override suspend fun migrate(connection: SQLiteConnection) {
		connection.execSQL("ALTER TABLE AlarmData ADD COLUMN mission TEXT DEFAULT NULL")
	}
}

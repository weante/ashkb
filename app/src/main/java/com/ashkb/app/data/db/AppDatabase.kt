package com.ashkb.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ashkb.app.data.entity.Alert
import com.ashkb.app.data.entity.BackupLedger
import com.ashkb.app.data.entity.BasdaiRecord
import com.ashkb.app.data.entity.BodyMeasure
import com.ashkb.app.data.entity.CheckupAttachment
import com.ashkb.app.data.entity.CheckupItem
import com.ashkb.app.data.entity.CheckupRecord
import com.ashkb.app.data.entity.DietProfile
import com.ashkb.app.data.entity.EmergencyContact
import com.ashkb.app.data.entity.EmergencyEvent
import com.ashkb.app.data.entity.ExerciseLog
import com.ashkb.app.data.entity.FlareEvent
import com.ashkb.app.data.entity.FoodAvoidItem
import com.ashkb.app.data.entity.ImagingRecord
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.data.entity.LabResult
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.MedicationChange
import com.ashkb.app.data.entity.MedicationLog
import com.ashkb.app.data.entity.ExercisePlan
import com.ashkb.app.data.entity.PlannedSlot
import com.ashkb.app.data.entity.PlannedSupplementSlot
import com.ashkb.app.data.entity.Profile
import com.ashkb.app.data.entity.Recipe
import com.ashkb.app.data.entity.ReportImportBatch
import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.data.entity.SymptomDaily
import com.ashkb.app.data.entity.VaccineRecord
import com.ashkb.app.data.entity.Vitals
import com.ashkb.app.data.entity.WeightLog

/**
 * 批次 2（测试安全网）：**数据库版本号的唯一来源**。
 *
 * 放在顶层是为了能在 `@Database(version = ...)` 注解里引用（注解需要编译期常量）。
 * 迁移测试按它逐级校验迁移清单无缺口——此前版本号只出现在注解里，测试无从校验。
 *
 * v1.0.77（批次 3b）：17 → 18，新增 `planned_slots`（计划槽位快照）。
 * v1.0.78（批次 4 收尾）：18 → 19，`lab_results` 新增 `ai_abnormal`（AI 导入的原始异常标记留档）。
 * v1.2.11（缺陷工单 A06 / B01）：19 → 20，`lab_results` 新增 `ref_low_inclusive` /
 *   `ref_high_inclusive`（参考边界是否包含，区分 `<5` 与 `≤5`），并新增
 *   `report_import_batches`（AI 报告导入批次指纹，挡重复导入）。
 * v1.2.13：20 → 21，`supplements` 新增 `daily_max_unit`（可空 TEXT，与 schemas/21.json 一致）。
 * v1.3.1（补剂排程对齐药品）：21 → 22，`supplements` 新增 `weekly_weekday` / `weekly_weekday2` /
 *   `cycle_days` / `start_date` 四列（与药品排期字段同口径），并新增 `planned_supplement_slots`
 *   （补剂版计划槛位快照，结构对应 `planned_slots`）。
 */
internal const val ASHKB_DB_VERSION = 22

@Database(
    entities = [
        Profile::class, Medication::class, MedicationLog::class, KbEntry::class, MedicationChange::class,
        SymptomDaily::class, BasdaiRecord::class, FlareEvent::class, ExerciseLog::class, Alert::class,
        Supplement::class, SupplementLog::class, Vitals::class, WeightLog::class, BodyMeasure::class,
        DietProfile::class, FoodAvoidItem::class, CheckupItem::class, CheckupRecord::class, LabResult::class,
        ImagingRecord::class, VaccineRecord::class, EmergencyEvent::class, EmergencyContact::class, BackupLedger::class,
        CheckupAttachment::class, Recipe::class, ExercisePlan::class, PlannedSlot::class,
        ReportImportBatch::class, PlannedSupplementSlot::class,
    ],
    version = ASHKB_DB_VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun medicationDao(): MedicationDao
    abstract fun medicationLogDao(): MedicationLogDao
    abstract fun kbEntryDao(): KbEntryDao
    abstract fun medicationChangeDao(): MedicationChangeDao
    abstract fun symptomDailyDao(): SymptomDailyDao
    abstract fun basdaiDao(): BasdaiDao
    abstract fun flareDao(): FlareDao
    abstract fun exerciseLogDao(): ExerciseLogDao
    abstract fun alertDao(): AlertDao
    abstract fun supplementDao(): SupplementDao
    abstract fun supplementLogDao(): SupplementLogDao
    abstract fun vitalsDao(): VitalsDao
    abstract fun weightLogDao(): WeightLogDao
    abstract fun bodyMeasureDao(): BodyMeasureDao
    abstract fun dietProfileDao(): DietProfileDao
    abstract fun foodAvoidItemDao(): FoodAvoidItemDao
    abstract fun checkupItemDao(): CheckupItemDao
    abstract fun checkupRecordDao(): CheckupRecordDao
    abstract fun labResultDao(): LabResultDao
    abstract fun imagingDao(): ImagingDao
    abstract fun vaccineRecordDao(): VaccineRecordDao
    abstract fun emergencyEventDao(): EmergencyEventDao
    abstract fun contactDao(): ContactDao
    abstract fun backupLedgerDao(): BackupLedgerDao
    abstract fun checkupAttachmentDao(): CheckupAttachmentDao
    abstract fun recipeDao(): RecipeDao
    abstract fun exercisePlanDao(): ExercisePlanDao

    /** v1.0.77（批次 3b）：计划槽位快照——计划剂量口径的完成度与漏服补发共用 */
    abstract fun plannedSlotDao(): PlannedSlotDao

    /** v1.2.11（缺陷工单 B01）：AI 报告导入批次指纹——挡重复导入 */
    abstract fun reportImportBatchDao(): ReportImportBatchDao

    /** v1.3.1（补剂排程对齐药品）：补剂版计划槛位快照——结构与职责对应 [plannedSlotDao] */
    abstract fun plannedSupplementSlotDao(): PlannedSupplementSlotDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        /** v2：新增 medication_changes（R17 停药原因分类） */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `medication_changes` (" +
                        "`id` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, `backfill` INTEGER NOT NULL, " +
                        "`med_id` TEXT, `med_key` TEXT NOT NULL, `change_type` TEXT NOT NULL, " +
                        "`old_snapshot` TEXT NOT NULL, `new_snapshot` TEXT NOT NULL, " +
                        "`effective_date` TEXT NOT NULL, `reason` TEXT NOT NULL, `reason_note` TEXT, " +
                        "`source` TEXT NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_changes_med_id` ON `medication_changes` (`med_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_medication_changes_effective_date` ON `medication_changes` (`effective_date`)")
            }
        }

        /** v3：P2 五表——symptom_daily / basdai_records / flare_events / exercise_logs / alerts */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `symptom_daily` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `morning_stiffness_min` INTEGER, `night_pain` INTEGER, " +
                        "`pain_score` INTEGER, `feverish` INTEGER NOT NULL, `fever_temp` REAL, " +
                        "`eye_symptom` INTEGER NOT NULL, `neuro_red_flag` INTEGER NOT NULL, " +
                        "`mood` INTEGER, `sleep` INTEGER, `fatigue` INTEGER, `notes` TEXT, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_symptom_daily_date` ON `symptom_daily` (`date`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `basdai_records` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `q1_fatigue` INTEGER NOT NULL, `q2_spine_pain` INTEGER NOT NULL, " +
                        "`q3_peripheral_pain` INTEGER NOT NULL, `q4_tender_points` INTEGER NOT NULL, " +
                        "`q5_stiffness_degree` INTEGER NOT NULL, `q6_stiffness_duration` INTEGER NOT NULL, " +
                        "`total` REAL NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_basdai_records_date` ON `basdai_records` (`date`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `flare_events` (" +
                        "`id` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, `start_date` TEXT NOT NULL, " +
                        "`end_date` TEXT, `status` TEXT NOT NULL, `trigger` TEXT NOT NULL, " +
                        "`actions_taken` TEXT, `severity_peak` INTEGER, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flare_events_start_date` ON `flare_events` (`start_date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flare_events_status` ON `flare_events` (`status`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exercise_logs` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `exc_id` TEXT, `exc_key` TEXT NOT NULL, " +
                        "`exc_name` TEXT NOT NULL, `grade` TEXT, `duration_min` INTEGER, `intensity` TEXT, " +
                        "`status` TEXT NOT NULL, `reason` TEXT, `fb_pain_change` TEXT, `fb_stiffness_change` TEXT, " +
                        "`fb_is_muscle_soreness` INTEGER, `fb_note` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_logs_date` ON `exercise_logs` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_logs_exc_id` ON `exercise_logs` (`exc_id`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `alerts` (" +
                        "`id` TEXT NOT NULL, `alert_type` TEXT NOT NULL, `severity` TEXT NOT NULL, " +
                        "`message` TEXT NOT NULL, `kb_ref` TEXT, `ref_date` TEXT, `created_at` TEXT NOT NULL, " +
                        "`ack_at` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_alerts_alert_type` ON `alerts` (`alert_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_alerts_created_at` ON `alerts` (`created_at`)")
            }
        }

        /** v4：P3 十三表——M2/M3 营养体征 + M6 复诊 + M7 紧急卡 */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // ---- M2 补剂 ----
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `supplements` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `brand` TEXT, `category` TEXT NOT NULL, " +
                        "`dose` TEXT NOT NULL, `frequency` TEXT NOT NULL, `times` TEXT, `take_with_food` TEXT, " +
                        "`prescribed` INTEGER NOT NULL, `is_archived` INTEGER NOT NULL, `notes` TEXT, " +
                        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplements_is_archived` ON `supplements` (`is_archived`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `supplement_logs` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `sup_id` TEXT, `sup_key` TEXT NOT NULL, " +
                        "`sup_name` TEXT NOT NULL, `dose_snapshot` TEXT NOT NULL, `scheduled_time` TEXT, " +
                        "`slot_key` TEXT, `status` TEXT NOT NULL, `reason` TEXT, `taken_at` TEXT, " +
                        "`notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplement_logs_date` ON `supplement_logs` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplement_logs_sup_id` ON `supplement_logs` (`sup_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_supplement_logs_date_sup_id_slot_key` ON `supplement_logs` (`date`, `sup_id`, `slot_key`)")
                // ---- M3 体征 / 体重 / 身体指标 ----
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vitals` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `temperature` REAL, `bp_sys` INTEGER, `bp_dia` INTEGER, " +
                        "`heart_rate` INTEGER, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vitals_date` ON `vitals` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vitals_recorded_at` ON `vitals` (`recorded_at`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `weight_logs` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `weight_kg` REAL NOT NULL, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_weight_logs_date` ON `weight_logs` (`date`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `body_measures` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `height_cm` REAL, `waist_cm` REAL, `hip_cm` REAL, " +
                        "`bmi` REAL, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_measures_date` ON `body_measures` (`date`)")
                // ---- M3 饮食画像 + 忌口 ----
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `diet_profile` (" +
                        "`id` INTEGER NOT NULL, `diet_pattern` TEXT NOT NULL, `seafood_freq` TEXT, " +
                        "`dairy_tolerant` TEXT, `alcohol_freq` TEXT, `caffeine_freq` TEXT, `notes` TEXT, " +
                        "`updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `food_avoid_items` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`severity` TEXT NOT NULL, `kb_ref` TEXT, `symptoms` TEXT, `notes` TEXT, " +
                        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_avoid_items_category` ON `food_avoid_items` (`category`)")
                // ---- M6 复诊 ----
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `checkup_items` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `check_type` TEXT NOT NULL, " +
                        "`cycle_days` INTEGER, `linked_med_id` TEXT, `kb_ref` TEXT, " +
                        "`is_active` INTEGER NOT NULL, `notes` TEXT, " +
                        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_items_check_type` ON `checkup_items` (`check_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_items_is_active` ON `checkup_items` (`is_active`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `checkup_records` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `item_id` TEXT, `item_name` TEXT NOT NULL, " +
                        "`check_type` TEXT NOT NULL, `status` TEXT NOT NULL, `hospital` TEXT, " +
                        "`doctor` TEXT, `next_date` TEXT, `conclusion` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_records_date` ON `checkup_records` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_records_item_id` ON `checkup_records` (`item_id`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lab_results` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `checkup_id` TEXT, `test_name` TEXT NOT NULL, " +
                        "`value` REAL, `value_text` TEXT, `unit` TEXT, `ref_low` REAL, `ref_high` REAL, " +
                        "`abnormal` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_results_date` ON `lab_results` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_results_test_name` ON `lab_results` (`test_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_results_checkup_id` ON `lab_results` (`checkup_id`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vaccine_records` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `vaccine_name` TEXT NOT NULL, `vaccine_type` TEXT NOT NULL, " +
                        "`dose` TEXT, `hospital` TEXT, `doctor_confirm` TEXT NOT NULL, `reaction` TEXT, " +
                        "`next_due_date` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vaccine_records_date` ON `vaccine_records` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vaccine_records_vaccine_type` ON `vaccine_records` (`vaccine_type`)")
                // ---- M7 紧急卡 ----
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `emergency_events` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`scene` TEXT NOT NULL, `severity` TEXT NOT NULL, `onset_time` TEXT, " +
                        "`symptoms` TEXT, `actions_taken` TEXT, `hospital_visit` INTEGER NOT NULL, " +
                        "`hospital_name` TEXT, `outcome` TEXT, `resolved_date` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_emergency_events_date` ON `emergency_events` (`date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_emergency_events_scene` ON `emergency_events` (`scene`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `contacts` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `relation` TEXT, `phone` TEXT NOT NULL, " +
                        "`is_emergency` INTEGER NOT NULL, `is_doctor` INTEGER NOT NULL, `hospital` TEXT, " +
                        "`notes` TEXT, `created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_contacts_is_emergency` ON `contacts` (`is_emergency`)")
            }
        }

        /** v5：P4 备份台账（R20 台账登记语义） */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `backup_ledger` (" +
                        "`id` TEXT NOT NULL, `ledger_type` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`target` TEXT NOT NULL, `file_name` TEXT, `row_total` INTEGER, " +
                        "`verify_ok` INTEGER, `detail` TEXT, `created_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_ledger_created_at` ON `backup_ledger` (`created_at`)")
            }
        }

        /** v6：P5 修订 R7——medications 新增 weekly_weekday2（BIW 每周两针第二星期） */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `medications` ADD COLUMN `weekly_weekday2` INTEGER")
            }
        }

        /** v7：v1.0.4 M6 影像记录（MRI/CT/X线，AI 导入） */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `imaging_records` (" +
                        "`id` TEXT NOT NULL, `exam_date` TEXT NOT NULL, `recorded_at` TEXT NOT NULL, " +
                        "`backfill` INTEGER NOT NULL, `modality` TEXT NOT NULL, `body_part` TEXT NOT NULL, " +
                        "`hospital` TEXT, `findings` TEXT, `conclusion` TEXT, `notes` TEXT, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_imaging_records_exam_date` ON `imaging_records` (`exam_date`)")
            }
        }

        /** v8：R1 分期三态化——存量 active → controlled（flare 为新增态；unknown 不动，引擎按 flare 保守处理） */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE `profile` SET `disease_stage` = 'controlled' WHERE `disease_stage` = 'active'")
            }
        }

        /**
         * v9：K 知识库检索优化——kb_entries 新增 search_text 拼接列。
         * 检索由「title OR summary OR payload 三列 LIKE」改为单列 LIKE（减少每行谓词求值），
         * 列可空以兼容旧备份恢复（旧备份无此列，由 BackupEngine 恢复后回填）。
         * 表达式必须与 domain/KbSearch.searchText 完全一致：换行（char(10)）分隔三字段。
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `kb_entries` ADD COLUMN `search_text` TEXT")
                db.execSQL(
                    "UPDATE `kb_entries` SET `search_text` = " +
                        "`title` || char(10) || `summary` || char(10) || `payload`"
                )
            }
        }

        /**
         * v10：三项规划缺口落地——
         * ① kb_entries.user_note（B2 知识库个人备注层，v3「双层结构」第二层）
         * ② profile.weight_target_low/high（C9 体重目标区间）
         * ③ checkup_attachments 新表（B10 复诊附件归档）
         *
         * 新列一律可空：旧备份无这些列，insertTable 按备份自身列集 INSERT，缺列留 NULL；
         * 三个新列 NULL 都是合法业务态（未写备注 / 未设目标），无需恢复后回填。
         */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `kb_entries` ADD COLUMN `user_note` TEXT")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `weight_target_low` REAL")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `weight_target_high` REAL")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `checkup_attachments` (" +
                        "`id` TEXT NOT NULL, `checkup_id` TEXT, `kind` TEXT NOT NULL, " +
                        "`file_name` TEXT NOT NULL, `mime` TEXT, `size_bytes` INTEGER NOT NULL, " +
                        "`display_name` TEXT, `note` TEXT, `created_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_attachments_checkup_id` ON `checkup_attachments` (`checkup_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_attachments_created_at` ON `checkup_attachments` (`created_at`)")
            }
        }

        /**
         * v11：化验 / 影像记录归属复诊记录（B10 后续增强）——
         * `imaging_records` 补 `checkup_id`（与 `lab_results.checkup_id` 对称）。
         *
         * 背景：此前 lab_results 虽有 checkup_id 列但 AI 导入恒写 null、imaging_records 连列都没有，
         * 导致「复诊记录 → 查看化验」永远查不到数据，且附件无法归档到对应复诊。
         * 归属由用户在化验 / 影像列表**手动选择**（不按日期自动猜，避免配错）。
         *
         * 可空：旧备份无此列 → 恢复后为 NULL = 尚未归属，属合法业务态，无需回填。
         */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `imaging_records` ADD COLUMN `checkup_id` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_imaging_records_checkup_id` ON `imaging_records` (`checkup_id`)")
            }
        }

        /**
         * v12（v1.0.35）：附件接入 WebDAV 同步——`checkup_attachments` 补 4 列：
         * `remote_path`（远端相对路径，null = 未上传）、`remote_sha256`、`synced_at`、
         * `deleted_at`（软删除墓碑，待远端清理）。
         *
         * 全部可空：旧备份无这些列 → 恢复后 = 未上传 / 未删除，合法业务态，**无需回填**。
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `checkup_attachments` ADD COLUMN `remote_path` TEXT")
                db.execSQL("ALTER TABLE `checkup_attachments` ADD COLUMN `remote_sha256` TEXT")
                db.execSQL("ALTER TABLE `checkup_attachments` ADD COLUMN `synced_at` TEXT")
                db.execSQL("ALTER TABLE `checkup_attachments` ADD COLUMN `deleted_at` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_checkup_attachments_remote_path` ON `checkup_attachments` (`remote_path`)")
            }
        }

        /**
         * v13（v1.0.37）：C6 服药三态——`medications` 补 `dose_state`（DoseState.name）与 `taper_note`。
         *
         * 全部可空：旧备份无这些列 → 恢复后 = 未设置（按 frequency 推断为固定 / 按需），
         * 属合法业务态，**无需回填**（两列均不参与 WHERE 过滤，只在读取时展示）。
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `medications` ADD COLUMN `dose_state` TEXT")
                db.execSQL("ALTER TABLE `medications` ADD COLUMN `taper_note` TEXT")
            }
        }

        /**
         * v14（v1.0.38）：B11 营养素每日上限警示——`supplements` 补 `dose_amount` / `dose_unit` / `daily_max`。
         *
         * 全部可空：旧备份无这些列 → 恢复后 = 未量化 / 未设上限，属合法业务态，**无需回填**
         * （三列均不参与 WHERE 过滤，只在读取时做算术比较）。
         */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `dose_amount` REAL")
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `dose_unit` TEXT")
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `daily_max` REAL")
            }
        }

        /**
         * v15（v1.0.39）：B3 推荐食谱库 + B7 周期康复计划模板——新增两张表。
         *
         * 新表无需特殊处理：`BackupEngine.tableNames` 走 `sqlite_master` 动态发现，
         * 新表自动进入备份 / 恢复范围；旧备份不含新表 → 恢复后为空，属预期。
         * 种子数据在应用启动时按需幂等种入（不放在迁移里，避免与后续种子更新冲突）。
         */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recipes` (" +
                        "`id` TEXT NOT NULL, `title` TEXT NOT NULL, `tags` TEXT NOT NULL, " +
                        "`ingredients` TEXT NOT NULL, `steps` TEXT NOT NULL, `sources` TEXT, " +
                        "`is_favorite` INTEGER NOT NULL, `is_seed` INTEGER NOT NULL, `notes` TEXT, " +
                        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_is_favorite` ON `recipes` (`is_favorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_is_seed` ON `recipes` (`is_seed`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exercise_plans` (" +
                        "`id` TEXT NOT NULL, `title` TEXT NOT NULL, `weeks` INTEGER NOT NULL, " +
                        "`stage_mode` TEXT NOT NULL, `week_structure` TEXT NOT NULL, " +
                        "`is_active` INTEGER NOT NULL, `is_seed` INTEGER NOT NULL, `start_date` TEXT, " +
                        "`notes` TEXT, `created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_plans_is_active` ON `exercise_plans` (`is_active`)")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.65 B12：极简模式记录进入时刻（与既有 ui_mode 列成对）
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `minimal_since` TEXT")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.67 C1：骶髂关节影像分期（改良纽约标准 0–IV）
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `sacroiliitis_grade` TEXT")
            }
        }

        /**
         * v1.0.77（批次 3b）：18 版新增 `planned_slots`（计划槽位快照）。
         *
         * 建表语句与两个索引**必须与 Room 导出的
         * `app/schemas/com.ashkb.app.data.db.AppDatabase/18.json` 里的 createSql 逐字一致**——
         * 升级路径（走本迁移）与全新安装（走 Room 建表）会因此得到完全相同的表结构，
         * 否则「老用户升级」与「新装用户」的库会长得不一样，且只在升级用户身上出问题。
         * 本次已逐表逐索引比对（见 `MigrationTableParityTest`，它把本迁移的建表结果与导出 schema 对齐）。
         *
         * 新表无需数据回填：旧库 / 旧备份里没有计划快照（= 该口径暂无覆盖），
         * 由物化例程在应用启动时按「今天-1 .. 今天+7」逐日填充。
         */
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `planned_slots` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `med_id` TEXT NOT NULL, " +
                        "`med_key` TEXT NOT NULL, `med_name` TEXT NOT NULL, `slot_key` TEXT, " +
                        "`slot_time` TEXT NOT NULL, `dose_snapshot` TEXT, `created_at` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_slots_date` ON `planned_slots` (`date`)")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_planned_slots_date_med_id_slot_key` " +
                        "ON `planned_slots` (`date`, `med_id`, `slot_key`)"
                )
            }
        }

        /**
         * v1.0.78（批次 4 收尾）：`lab_results` 补 `ai_abnormal`（AI 导入的原始异常标记）。
         *
         * 为什么加这一列：v1.0.77 把 `abnormal` 交给「本地参考范围判定优先」后，AI 的原始标记被本地判读
         * 覆盖掉了——「AI 说正常、本地判读偏高」这类分歧在库里彻底消失。维护者口径是
         * 「本地优先 + **AI 标记并列展示**」，故两列并存：
         * `abnormal` = 本地判读结果（无参考范围时沿用 AI 值兜底），`ai_abnormal` = AI 原值（只读留档）。
         *
         * 列定义与 Room 导出的 `19.json` 中 `lab_results` 的 `` `ai_abnormal` TEXT `` **逐字一致**
         * （含反引号写法），由 `MigrationTableParityTest` 逐列比对锁住。
         * 唯一无法一致的是**列位置**：`ALTER TABLE ... ADD COLUMN` 只能追加到末尾（Room 新建库时按实体
         * 声明序排在 `abnormal` 之后）。SQLite 按列名取值，位置差异不影响任何读写路径。
         *
         * 可空、无默认值、**不回填**：旧行 / 旧备份都没有这一列 → NULL = 「非 AI 导入 / AI 未给标记」，
         * 属合法业务态；回填反而会把本地判读伪造成「AI 当初也这么标」。
         */
        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `lab_results` ADD COLUMN `ai_abnormal` TEXT")
            }
        }

        /**
         * v1.2.11（缺陷工单 A06 / B01）：19 → 20。
         *
         * 两件事：
         *  ① `lab_results` 增加 `ref_low_inclusive` / `ref_high_inclusive`——参考边界是否包含。
         *     化验单上 `<5` 与 `≤5` 是两种语义，此前解析器把两者都存成 `refHigh = 5` 并一律
         *     按包含边界判读，于是 `<5` 被悄悄放宽成 `≤5`（5 这个真实的偏高值被标成正常）。
         *     **默认值必须是 1（包含）**：存量数据与旧备份的语义本来就是包含边界，写成 0 会把
         *     库里所有旧记录的含义整体改掉。`NOT NULL DEFAULT 1` 让迁移本身也把旧行落成 1。
         *  ② 新增 `report_import_batches`（AI 报告导入批次指纹）——同一份报告重复导入不再重复写行。
         *     建表语句必须与 Room 导出的 `schemas/…/20.json` 逐字一致，否则 `SchemaDriftTest` 会红。
         */
        private val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `lab_results` ADD COLUMN `ref_low_inclusive` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `lab_results` ADD COLUMN `ref_high_inclusive` INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `report_import_batches` (" +
                        "`id` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`fingerprint` TEXT NOT NULL, " +
                        "`row_count` INTEGER NOT NULL, " +
                        "`imported_at` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_report_import_batches_fingerprint` " +
                        "ON `report_import_batches` (`fingerprint`)",
                )
            }
        }

        /**
         * v1.2.13（审查报告 §十 第 2 条）：补剂的每日上限有了自己的单位。
         *
         * 只加一列、可空、**不设默认值**。默认值在这里毫无意义：`DEFAULT ''` 与 `DEFAULT NULL`
         * 在业务上都是「没填」，而 `daily_max_unit IS NULL` 正是 [SupplementLimits.exceedsDailyMax]
         * 判定「沿用单次剂量单位」的依据，写空串反而要多一层归一化。
         *
         * 迁移必须与 Room 导出的 `schemas/…/21.json` 逐字一致，否则 `SchemaDriftTest` 会红。
         */
        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `daily_max_unit` TEXT")
            }
        }

        /**
         * v1.3.1（补剂排程对齐药品）：21 → 22。
         *
         * `supplements` 四列全部可空追加（`ALTER TABLE ADD COLUMN` 的硬限制：新列不能是
         * `NOT NULL` 且无默认值，除非给默认值）。`start_date` 用 `NOT NULL DEFAULT ''`
         * 满足 Room 对非空列的要求，随后第二步把存量行的空字符串规整成 `created_at` 的
         * 日期部分——没有更好锚点时用创建日兜底，不会让存量补剂"回溯"出从未存在的计划历史。
         *
         * `frequency` 列同一批顺手规整：此前只会是裸字符串 `"daily"`（UI 从未给出过别的值），
         * 迁移后统一改成与 `MedFrequency.name` 同口径的大写枚举名，供 `ScheduleSpec` 解析。
         * 不规整的风险：`MedFrequency.fromKey("daily")`——`fromKey` 是大小写不敏感匹配
         * （见 `MedFrequency.fromKey` 的 KDoc），`"daily"` 本来就能被正确识别为 `DAILY`，
         * 这一步严格说不是必需的，但统一存库口径能避免未来有人直接读 SQL 时产生"怎么是小写"的疑惑。
         */
        private val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `weekly_weekday` INTEGER")
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `weekly_weekday2` INTEGER")
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `cycle_days` INTEGER")
                db.execSQL("ALTER TABLE `supplements` ADD COLUMN `start_date` TEXT NOT NULL DEFAULT ''")
                backfillSupplementSchedule(db)
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `planned_supplement_slots` (" +
                        "`id` TEXT NOT NULL, `date` TEXT NOT NULL, `sup_id` TEXT NOT NULL, " +
                        "`sup_key` TEXT NOT NULL, `sup_name` TEXT NOT NULL, `slot_key` TEXT, " +
                        "`slot_time` TEXT NOT NULL, `dose_snapshot` TEXT, `created_at` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_planned_supplement_slots_date` " +
                        "ON `planned_supplement_slots` (`date`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_planned_supplement_slots_date_sup_id_slot_key` " +
                        "ON `planned_supplement_slots` (`date`, `sup_id`, `slot_key`)"
                )
            }
        }

        /**
         * v1.3.5（审查 B1 / T19）：当前版本补剂排期的**唯一**回填口径。
         *
         * 由 [MIGRATION_21_22] 与恢复链路（`RestoreTempDatabase.migrateToCurrent`）共用：
         * 前者解决 21→22 升级，后者在跑完迁移链后兜住「全新安装的 v22 库里 startDate 默认空串」
         * 写进备份再恢复的情形。两处共用同一函数，避免恢复路径再次手抄 SQL 造成 A1 复发。
         */
        internal fun backfillSupplementSchedule(db: SupportSQLiteDatabase) {
            db.execSQL(
                "UPDATE supplements SET start_date = substr(created_at, 1, 10) " +
                    "WHERE start_date IS NULL OR start_date = ''"
            )
            db.execSQL(
                "UPDATE supplements SET frequency = 'DAILY' WHERE frequency = 'daily' OR frequency IS NULL"
            )
        }

        /**
         * 批次 2（测试安全网）：**迁移清单的唯一来源**。
         *
         * 由 [get] 与迁移测试共用。此前清单直接内联在 `addMigrations(...)` 里，测试看不到，
         * 于是「版本号加了、迁移忘了写/忘了注册」只能等用户升级时崩才发现——
         * 现在有单测按 [DB_VERSION] 逐级校验无缺口（见 `MigrationCoverageTest`）。
         */
        internal val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
            MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
            MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
            MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22,
        )

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "ashkb.db"
                ).addMigrations(*ALL_MIGRATIONS).build().also { instance = it }
            }
    }
}

object Ids {

    private const val BASE36 = "0123456789abcdefghijklmnopqrstuvwxyz"

    /**
     * 随机尾长度。v1.2.10（审查 L8）由 3 位（36³ ≈ 4.7 万）加长到 8 位（36⁸ ≈ 2.8 万亿）。
     *
     * 原来的 3 位只够「同一毫秒内两次调用基本不撞」，而物化一次计划槽位要在同一两毫秒内生成
     * 几十行；项目自己也发现了这件事——`MedicationRepository` 的 [uniqueSlotId] 专门为此加了
     * 计数后缀，注释写着「取一个**本批内唯一**的主键……撞尾时加计数后缀而不是重摇随机数」。
     * 那道防线**只在物化槽位这一条路上**，其它 30 多处调用点（用药记录、症状、体重、附件、
     * 化验、疫苗、急诊事件……）走的是裸 [new]，而撞尾的后果是主键冲突后 `INSERT OR IGNORE`
     * 静默丢行。加长随机尾比给每个写入点都套一层去重便宜得多，也修得住根本原因。
     *
     * 格式不变（`前缀-时间基36进制的毫秒数+随机尾`）：主键只要求本地唯一，不参与任何解析。
     */
    private const val RANDOM_TAIL_CHARS = 8

    /** 语义化主键：前缀 + 时间基 36 进制 + 随机尾，本地唯一即可 */
    fun new(prefix: String): String {
        val t = System.currentTimeMillis().toString(36)
        val r = (0 until RANDOM_TAIL_CHARS).map { BASE36[(0..35).random()] }.joinToString("")
        return "$prefix-$t$r"
    }
}

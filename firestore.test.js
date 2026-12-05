const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_1";
const TEACHER_UID = "teacher_uid_1";
const STUDENT_A_UID = "student_uid_a";
const STUDENT_B_UID = "student_uid_b";
const STUDENT_OTHER_CLASS_UID = "student_uid_c";
const ACCESS_CODE_HASH = "1ba8a6076efe6ceb73aa8f036b38e3567037626f118a3eeeff4c56ce6e86a066";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedRolesAndClasses() {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      fullName: "Principal Sharma",
      email: "admin@vidyasagar.edu",
      accessCodeHash: ACCESS_CODE_HASH,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("teachers").doc(TEACHER_UID).set({
      userId: TEACHER_UID,
      fullName: "Prof. Verma",
      email: "verma@vidyasagar.edu",
      gender: "MALE",
      assignedClassIds: ["class_9_A", "class_3_A"],
      accessCodeHash: ACCESS_CODE_HASH,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("classes").doc("class_9_A").set({
      name: "Class 9",
      level: 9,
      section: "A",
      tier: "SENIOR",
      attendanceMode: "OTP",
      assignedTeacherIds: [TEACHER_UID],
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("classes").doc("class_3_A").set({
      name: "Class 3",
      level: 3,
      section: "A",
      tier: "JUNIOR",
      attendanceMode: "MANUAL",
      assignedTeacherIds: [TEACHER_UID],
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("classes").doc("class_10_A").set({
      name: "Class 10",
      level: 10,
      section: "A",
      tier: "SENIOR",
      attendanceMode: "OTP",
      assignedTeacherIds: [],
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("students").doc(STUDENT_A_UID).set({
      userId: STUDENT_A_UID,
      fullName: "Aarav Gupta",
      rollNumber: "9A-01",
      classId: "class_9_A",
      className: "Class 9",
      classLevel: 9,
      section: "A",
      gender: "MALE",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("students").doc(STUDENT_B_UID).set({
      userId: STUDENT_B_UID,
      fullName: "Ananya Sen",
      rollNumber: "9A-02",
      classId: "class_9_A",
      className: "Class 9",
      classLevel: 9,
      section: "A",
      gender: "FEMALE",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("students").doc(STUDENT_OTHER_CLASS_UID).set({
      userId: STUDENT_OTHER_CLASS_UID,
      fullName: "Rohan Das",
      rollNumber: "10A-01",
      classId: "class_10_A",
      className: "Class 10",
      classLevel: 10,
      section: "A",
      gender: "MALE",
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedRolesAndClasses();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("classes").get());
  await assertFails(unauthDb.collection("students").doc(STUDENT_A_UID).get());
  await assertFails(unauthDb.collection("attendance_records").get());
  await assertFails(unauthDb.collection("settings").doc(STUDENT_A_UID).get());
});

test("Admin & Teacher registration requires exact accessCodeHash", async () => {
  const ts = pastDate();
  const newUserDb = testEnv.authenticatedContext("new_user_1").firestore();

  // Wrong access code hash fails
  await assertFails(
    newUserDb.collection("admins").doc("new_user_1").set({
      userId: "new_user_1",
      fullName: "Attacker",
      email: "attacker@example.com",
      accessCodeHash: "0".repeat(64),
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    newUserDb.collection("teachers").doc("new_user_1").set({
      userId: "new_user_1",
      fullName: "Attacker",
      email: "attacker@example.com",
      gender: "MALE",
      assignedClassIds: [],
      accessCodeHash: "0".repeat(64),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Correct access code hash succeeds
  await assertSucceeds(
    newUserDb.collection("teachers").doc("new_user_1").set({
      userId: "new_user_1",
      fullName: "New Teacher",
      email: "teacher@vidyasagar.edu",
      gender: "FEMALE",
      assignedClassIds: [],
      accessCodeHash: ACCESS_CODE_HASH,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Student class privacy and own-profile isolation", async () => {
  await seedRolesAndClasses();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();

  // Student A can read own profile and query classmates in class_9_A
  await assertSucceeds(stuADb.collection("students").doc(STUDENT_A_UID).get());
  await assertSucceeds(stuADb.collection("students").where("classId", "==", "class_9_A").get());

  // Student A CANNOT read or list students in class_10_A or unfiltered students
  await assertFails(stuADb.collection("students").doc(STUDENT_OTHER_CLASS_UID).get());
  await assertFails(stuADb.collection("students").where("classId", "==", "class_10_A").get());
  await assertFails(stuADb.collection("students").get());

  // Student A can update own photoUrl only, cannot alter rollNumber or classId
  await assertSucceeds(
    stuADb.collection("students").doc(STUDENT_A_UID).update({
      photoUrl: "https://example.com/photo.jpg",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    stuADb.collection("students").doc(STUDENT_A_UID).update({
      rollNumber: "9A-99",
      updatedAt: pastDate(500),
    })
  );
});

test("Senior OTP attendance submission & anti-reuse / anti-tamper rules", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(3000);
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();
  const stuCDb = testEnv.authenticatedContext(STUDENT_OTHER_CLASS_UID).firestore();

  // Teacher opens daily OTP session for Class 9 A
  const sessionId = "class_9_A_2026-12-03";
  await assertSucceeds(
    teacherDb.collection("attendance_sessions").doc(sessionId).set({
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      attendanceMode: "OTP",
      otpCode: "4837",
      status: "OPEN",
      teacherId: TEACHER_UID,
      teacherName: "Prof. Verma",
      expiresAtEpochMs: Date.now() + 3600000,
      autoAbsentProcessed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Student A checks non-existent attendance record before submitting OTP (must succeed with exists=false, not PERMISSION_DENIED)
  const recordId = `class_9_A_2026-12-03_${STUDENT_A_UID}`;
  const preCheckSnap = await assertSucceeds(stuADb.collection("attendance_records").doc(recordId).get());
  if (preCheckSnap.exists) throw new Error("Expected non-existent record before OTP submit");

  // Student A submits valid OTP attendance record
  await assertSucceeds(
    stuADb.collection("attendance_records").doc(recordId).set({
      studentId: STUDENT_A_UID,
      studentName: "Aarav Gupta",
      rollNumber: "9A-01",
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      monthKey: "2026-12",
      yearKey: "2026",
      status: "PRESENT",
      method: "OTP",
      sessionId,
      markedByUid: STUDENT_A_UID,
      markedByName: "Aarav Gupta",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Student A cannot overwrite or modify their own attendance record
  await assertFails(
    stuADb.collection("attendance_records").doc(recordId).update({
      status: "ABSENT",
      updatedAt: pastDate(500),
    })
  );

  // Student C (Class 10) cannot submit OTP attendance for Class 9
  await assertFails(
    stuCDb.collection("attendance_records").doc(`class_9_A_2026-12-03_${STUDENT_OTHER_CLASS_UID}`).set({
      studentId: STUDENT_OTHER_CLASS_UID,
      studentName: "Rohan Das",
      rollNumber: "10A-01",
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      monthKey: "2026-12",
      yearKey: "2026",
      status: "PRESENT",
      method: "OTP",
      sessionId,
      markedByUid: STUDENT_OTHER_CLASS_UID,
      markedByName: "Rohan Das",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Student A can list own attendance records, cannot list all records or another student's
  await assertSucceeds(stuADb.collection("attendance_records").where("studentId", "==", STUDENT_A_UID).get());
  await assertFails(stuADb.collection("attendance_records").where("studentId", "==", STUDENT_B_UID).get());
  await assertFails(stuADb.collection("attendance_records").get());

  // Teacher closes session and overrides Student B as ABSENT
  await assertSucceeds(
    teacherDb.collection("attendance_sessions").doc(sessionId).update({
      status: "CLOSED",
      autoAbsentProcessed: true,
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(
    teacherDb.collection("attendance_records").doc(`class_9_A_2026-12-03_${STUDENT_B_UID}`).set({
      studentId: STUDENT_B_UID,
      studentName: "Ananya Sen",
      rollNumber: "9A-02",
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      monthKey: "2026-12",
      yearKey: "2026",
      status: "ABSENT",
      method: "AUTO_ABSENT",
      sessionId,
      markedByUid: TEACHER_UID,
      markedByName: "Prof. Verma",
      createdAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );

  // Student B cannot submit OTP after session is CLOSED
  await assertFails(
    testEnv.authenticatedContext(STUDENT_B_UID).firestore()
      .collection("attendance_records").doc(`class_9_A_2026-12-03_${STUDENT_B_UID}_retry`).set({
        studentId: STUDENT_B_UID,
        studentName: "Ananya Sen",
        rollNumber: "9A-02",
        classId: "class_9_A",
        className: "Class 9",
        dateKey: "2026-12-03",
        monthKey: "2026-12",
        yearKey: "2026",
        status: "PRESENT",
        method: "OTP",
        sessionId,
        markedByUid: STUDENT_B_UID,
        markedByName: "Ananya Sen",
        createdAt: pastDate(200),
        updatedAt: pastDate(200),
      })
  );
});

test("User settings theme persistence is strictly owner-only", async () => {
  const ts = pastDate();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();
  const stuBDb = testEnv.authenticatedContext(STUDENT_B_UID).firestore();

  await assertSucceeds(
    stuADb.collection("settings").doc(STUDENT_A_UID).set({
      userId: STUDENT_A_UID,
      themeMode: "DARK",
      displayName: "Aarav Gupta",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    stuADb.collection("settings").doc(STUDENT_A_UID).update({
      themeMode: "LIGHT",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(stuBDb.collection("settings").doc(STUDENT_A_UID).get());
});

test("Teachers can manage Junior (1-8) students, read all classes, and cannot delete Senior (9-12) students", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(2000);
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  // Teacher can read all classes including unassigned class_10_A
  await assertSucceeds(teacherDb.collection("classes").get());
  await assertSucceeds(teacherDb.collection("students").where("classId", "==", "class_10_A").get());

  // Teacher can create, edit, and delete a Junior student in class_3_A
  await assertSucceeds(
    teacherDb.collection("students").doc("junior_stu_1").set({
      userId: "junior_stu_1",
      fullName: "Meera Nair",
      rollNumber: "3A-01",
      classId: "class_3_A",
      className: "Class 3",
      classLevel: 3,
      section: "A",
      gender: "FEMALE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    teacherDb.collection("students").doc("junior_stu_1").update({
      fullName: "Meera R. Nair",
      rollNumber: "3A-02",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(teacherDb.collection("students").doc("junior_stu_1").delete());

  // Teacher CANNOT create or delete a Senior student (class 9-12)
  await assertFails(
    teacherDb.collection("students").doc("senior_stu_bad").set({
      userId: "senior_stu_bad",
      fullName: "Unauthorized Senior",
      rollNumber: "9A-99",
      classId: "class_9_A",
      className: "Class 9",
      classLevel: 9,
      section: "A",
      gender: "MALE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(teacherDb.collection("students").doc(STUDENT_A_UID).delete());

  // Admin CAN delete or add Senior students
  await assertSucceeds(
    adminDb.collection("students").doc("senior_stu_admin").set({
      userId: "senior_stu_admin",
      fullName: "Kabir Roy",
      rollNumber: "9A-05",
      classId: "class_9_A",
      className: "Class 9",
      classLevel: 9,
      section: "A",
      gender: "MALE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(adminDb.collection("students").doc("senior_stu_admin").delete());
});

test("Only Admin can manage roles (Add/Remove Admin, Promote/Demote Teacher & Student)", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(2000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const stuDb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();

  // Student and Teacher CANNOT add or remove admins or promote users
  await assertFails(
    stuDb.collection("admins").doc("new_admin_1").set({
      userId: "new_admin_1",
      fullName: "Fake Admin",
      email: "fake@vidyasagar.edu",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(teacherDb.collection("admins").doc(ADMIN_UID).delete());
  await assertFails(stuDb.collection("teachers").doc(TEACHER_UID).delete());

  // Admin can add another Admin, demote Admin to Teacher, promote Teacher to Admin, and promote Student to Teacher
  await assertSucceeds(
    adminDb.collection("admins").doc("new_admin_2").set({
      userId: "new_admin_2",
      fullName: "Vice Principal",
      email: "vp@vidyasagar.edu",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(adminDb.collection("admins").doc("new_admin_2").delete());

  // Promote Student A to Teacher atomically
  const promoBatch = adminDb.batch();
  promoBatch.set(adminDb.collection("teachers").doc(STUDENT_A_UID), {
    userId: STUDENT_A_UID,
    fullName: "Aarav Gupta",
    email: "aarav@vidyasagar.edu",
    gender: "MALE",
    assignedClassIds: [],
    createdAt: ts,
    updatedAt: ts,
  });
  promoBatch.delete(adminDb.collection("students").doc(STUDENT_A_UID));
  await assertSucceeds(promoBatch.commit());

  // Promote Teacher to Admin atomically
  const adminBatch = adminDb.batch();
  adminBatch.set(adminDb.collection("admins").doc(TEACHER_UID), {
    userId: TEACHER_UID,
    fullName: "Prof. Verma",
    email: "verma@vidyasagar.edu",
    createdAt: ts,
    updatedAt: ts,
  });
  adminBatch.delete(adminDb.collection("teachers").doc(TEACHER_UID));
  await assertSucceeds(adminBatch.commit());
});

test("Expired OTP session is rejected server-side even while status is OPEN", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(5000);
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();
  const sessionId = "class_9_A_2026-12-03";

  await assertSucceeds(
    teacherDb.collection("attendance_sessions").doc(sessionId).set({
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      attendanceMode: "OTP",
      otpCode: "9124",
      status: "OPEN",
      teacherId: TEACHER_UID,
      teacherName: "Prof. Verma",
      expiresAtEpochMs: Date.now() - 60000,
      autoAbsentProcessed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    stuADb.collection("attendance_records").doc(`class_9_A_2026-12-03_${STUDENT_A_UID}`).set({
      studentId: STUDENT_A_UID,
      studentName: "Aarav Gupta",
      rollNumber: "9A-01",
      classId: "class_9_A",
      className: "Class 9",
      dateKey: "2026-12-03",
      monthKey: "2026-12",
      yearKey: "2026",
      status: "PRESENT",
      method: "OTP",
      sessionId,
      markedByUid: STUDENT_A_UID,
      markedByName: "Aarav Gupta",
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Junior manual attendance & reports permissions enforce role boundaries", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(3000);
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("students").doc("junior_stu_manual").set({
      userId: "junior_stu_manual",
      fullName: "Diya Sen",
      rollNumber: "3A-07",
      classId: "class_3_A",
      className: "Class 3",
      classLevel: 3,
      section: "A",
      gender: "FEMALE",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Teacher can mark Junior student Present manually and override later
  const juniorRecId = "class_3_A_2026-12-03_junior_stu_manual";
  await assertSucceeds(
    teacherDb.collection("attendance_records").doc(juniorRecId).set({
      studentId: "junior_stu_manual",
      studentName: "Diya Sen",
      rollNumber: "3A-07",
      classId: "class_3_A",
      className: "Class 3",
      dateKey: "2026-12-03",
      monthKey: "2026-12",
      yearKey: "2026",
      status: "PRESENT",
      method: "MANUAL",
      sessionId: "class_3_A_2026-12-03",
      markedByUid: TEACHER_UID,
      markedByName: "Prof. Verma",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    teacherDb.collection("attendance_records").doc(juniorRecId).update({
      status: "ABSENT",
      method: "OVERRIDE",
      markedByUid: TEACHER_UID,
      markedByName: "Prof. Verma",
      updatedAt: pastDate(200),
    })
  );

  // Teacher can archive attendance report; Student cannot read or write attendance_reports
  await assertSucceeds(
    teacherDb.collection("attendance_reports").doc("DAILY_class_3_A_2026-12-03").set({
      reportType: "DAILY",
      periodKey: "2026-12-03",
      classId: "class_3_A",
      className: "Class 3",
      totalStudents: 1,
      presentCount: 0,
      absentCount: 1,
      attendancePercentage: 0,
      generatedByUid: TEACHER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(stuADb.collection("attendance_reports").get());
  await assertFails(
    stuADb.collection("attendance_reports").doc("FAKE_REPORT").set({
      reportType: "DAILY",
      periodKey: "2026-12-03",
      classId: "class_9_A",
      className: "Class 9",
      totalStudents: 1,
      presentCount: 1,
      absentCount: 0,
      attendancePercentage: 100,
      generatedByUid: STUDENT_A_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Students and Teachers can store cloud-synced profile photoUrl (Storage URL or compact JPEG data URL) within 65536 chars", async () => {
  await seedRolesAndClasses();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();

  const validDataUrl = "data:image/jpeg;base64," + "A".repeat(4000);
  await assertSucceeds(
    stuADb.collection("students").doc(STUDENT_A_UID).update({
      photoUrl: validDataUrl,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    teacherDb.collection("teachers").doc(TEACHER_UID).update({
      photoUrl: validDataUrl,
      updatedAt: pastDate(100),
    })
  );

  // Reject oversized photoUrl (> 65536 bytes)
  const oversized = "data:image/jpeg;base64," + "A".repeat(70000);
  await assertFails(
    stuADb.collection("students").doc(STUDENT_A_UID).update({
      photoUrl: oversized,
      updatedAt: pastDate(50),
    })
  );
});

test("Factory Reset permissions: Admin can wipe all data, settings, system_state, and recreate Class 1-12; non-Admins denied", async () => {
  await seedRolesAndClasses();
  const ts = pastDate(1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const stuADb = testEnv.authenticatedContext(STUDENT_A_UID).firestore();

  // Seed user settings and system_state/install
  await assertSucceeds(
    stuADb.collection("settings").doc(STUDENT_A_UID).set({
      userId: STUDENT_A_UID,
      themeMode: "DARK",
      displayName: "Aarav Gupta",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("system_state").doc("install").set({
      firstAdminSetupComplete: true,
      updatedAt: ts,
    })
  );

  // Teacher & Student cannot write/delete system_state or list/delete other users' settings
  await assertFails(
    teacherDb.collection("system_state").doc("install").set({
      firstAdminSetupComplete: false,
      updatedAt: ts,
    })
  );
  await assertFails(stuADb.collection("system_state").doc("install").delete());
  await assertFails(teacherDb.collection("settings").get());
  await assertFails(teacherDb.collection("settings").doc(STUDENT_A_UID).delete());

  // Any signed-in user can read system_state/install
  await assertSucceeds(stuADb.collection("system_state").doc("install").get());

  // Admin can list and delete all settings, students, teachers, classes, recreate fresh Class 1-12, delete system_state/install, and delete own admin doc LAST
  const settingsSnap = await assertSucceeds(adminDb.collection("settings").get());
  for (const d of settingsSnap.docs) {
    await assertSucceeds(d.ref.delete());
  }
  const stuSnap = await assertSucceeds(adminDb.collection("students").get());
  for (const d of stuSnap.docs) {
    await assertSucceeds(d.ref.delete());
  }
  const teachSnap = await assertSucceeds(adminDb.collection("teachers").get());
  for (const d of teachSnap.docs) {
    await assertSucceeds(d.ref.delete());
  }
  const clsSnap = await assertSucceeds(adminDb.collection("classes").get());
  for (const d of clsSnap.docs) {
    await assertSucceeds(d.ref.delete());
  }
  for (let level = 1; level <= 12; level++) {
    await assertSucceeds(
      adminDb.collection("classes").doc(`class_${level}_A`).set({
        name: `Class ${level}`,
        level,
        section: "A",
        tier: level <= 8 ? "JUNIOR" : "SENIOR",
        attendanceMode: level <= 8 ? "MANUAL" : "OTP",
        assignedTeacherIds: [],
        createdBy: ADMIN_UID,
        createdAt: pastDate(500),
        updatedAt: pastDate(500),
      })
    );
  }
  await assertSucceeds(adminDb.collection("system_state").doc("install").delete());
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN_UID).delete());

  // After self-admin deletion, adminDb is no longer admin
  await assertFails(adminDb.collection("classes").doc("class_1_A").delete());
});


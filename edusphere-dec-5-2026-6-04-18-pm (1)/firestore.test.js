const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SUPER_ADMIN_UID = "super_admin_1";
const SUPER_ADMIN_EMAIL = "Neuroforge3@gmail.com";
const SUPER_ADMIN_2_UID = "super_admin_2";
const SUPER_ADMIN_2_EMAIL = "gmg4750@gmail.com";
const PRINCIPAL_UID = "principal_1";
const PRINCIPAL_EMAIL = "principal@oakridge.edu";
const DELEGATED_TEACHER_UID = "teacher_delegated";
const DELEGATED_TEACHER_EMAIL = "teacher1@oakridge.edu";
const REGULAR_TEACHER_UID = "teacher_regular";
const REGULAR_TEACHER_EMAIL = "teacher2@oakridge.edu";
const PARENT_UID = "parent_1";
const PARENT_EMAIL = "parent@oakridge.edu";
const STUDENT_A_UID = "student_a";
const STUDENT_A_EMAIL = "alice@oakridge.edu";
const STUDENT_B_UID = "student_b";
const STUDENT_B_EMAIL = "bob@oakridge.edu";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowDate(offsetMs = -2000) {
  return new Date(Date.now() + offsetMs);
}

async function seedHierarchy() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const created = nowDate(-10000);
    const baseUser = (uid, fullName, email, role, createdByUid, createdByRole, canCreateTeachers, extra = {}) => ({
      userId: uid,
      fullName,
      email,
      role,
      status: "ACTIVE",
      createdByUserId: createdByUid,
      createdByRole,
      canCreateTeachers,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "Grade 10",
      section: "A",
      studentCode: uid.toUpperCase(),
      linkedStudentIds: [],
      assignedClasses: [],
      faceEnrolled: false,
      createdAt: created,
      updatedAt: created,
      ...extra,
    });

    await db.collection("users").doc(SUPER_ADMIN_UID).set(
      baseUser(SUPER_ADMIN_UID, "Neuroforge SuperAdmin", SUPER_ADMIN_EMAIL, "SUPER_ADMIN", SUPER_ADMIN_UID, "SYSTEM", true)
    );
    await db.collection("users").doc(PRINCIPAL_UID).set(
      baseUser(PRINCIPAL_UID, "Dr. Rao", PRINCIPAL_EMAIL, "PRINCIPAL", SUPER_ADMIN_UID, "SUPER_ADMIN", true)
    );
    await db.collection("users").doc(DELEGATED_TEACHER_UID).set(
      baseUser(DELEGATED_TEACHER_UID, "Ms. Patel", DELEGATED_TEACHER_EMAIL, "TEACHER", PRINCIPAL_UID, "PRINCIPAL", true, {
        assignedClasses: ["Grade 10 • A"],
      })
    );
    await db.collection("users").doc(REGULAR_TEACHER_UID).set(
      baseUser(REGULAR_TEACHER_UID, "Mr. Kim", REGULAR_TEACHER_EMAIL, "TEACHER", DELEGATED_TEACHER_UID, "TEACHER", false, {
        assignedClasses: ["Grade 10 • B"],
      })
    );
    await db.collection("users").doc(STUDENT_A_UID).set(
      baseUser(STUDENT_A_UID, "Alice Rivera", STUDENT_A_EMAIL, "STUDENT", PRINCIPAL_UID, "PRINCIPAL", false, {
        studentProfileId: "sp_alice",
      })
    );
    await db.collection("users").doc(STUDENT_B_UID).set(
      baseUser(STUDENT_B_UID, "Bob Chen", STUDENT_B_EMAIL, "STUDENT", PRINCIPAL_UID, "PRINCIPAL", false, {
        studentProfileId: "sp_bob",
      })
    );
    await db.collection("users").doc(PARENT_UID).set(
      baseUser(PARENT_UID, "Elena Rivera", PARENT_EMAIL, "PARENT", SUPER_ADMIN_UID, "SUPER_ADMIN", false, {
        linkedStudentIds: [STUDENT_A_UID, "sp_alice"],
      })
    );
  });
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("SuperAdmin bootstrap allows both Neuroforge3@gmail.com and gmg4750@gmail.com; rejects non-bootstrapped SuperAdmin", async () => {
  const created = nowDate();
  const sa1Db = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const sa2Db = testEnv.authenticatedContext(SUPER_ADMIN_2_UID, {
    email: SUPER_ADMIN_2_EMAIL,
    email_verified: true,
  }).firestore();
  const intruderDb = testEnv.authenticatedContext("intruder_1", {
    email: "intruder@oakridge.edu",
    email_verified: true,
  }).firestore();

  const superAdminPayload = (uid, email) => ({
    userId: uid,
    fullName: "Super Admin",
    email,
    role: "SUPER_ADMIN",
    status: "ACTIVE",
    createdByUserId: uid,
    createdByRole: "SYSTEM",
    canCreateTeachers: true,
    schoolName: "Oakridge Smart Academy",
    gradeClass: "System",
    section: "All",
    studentCode: "SA-001",
    linkedStudentIds: [],
    assignedClasses: [],
    faceEnrolled: false,
    createdAt: created,
    updatedAt: created,
  });

  await assertSucceeds(sa1Db.collection("users").doc(SUPER_ADMIN_UID).set(superAdminPayload(SUPER_ADMIN_UID, SUPER_ADMIN_EMAIL)));
  await assertSucceeds(sa2Db.collection("users").doc(SUPER_ADMIN_2_UID).set(superAdminPayload(SUPER_ADMIN_2_UID, SUPER_ADMIN_2_EMAIL)));
  await assertFails(intruderDb.collection("users").doc("intruder_1").set(superAdminPayload("intruder_1", "intruder@oakridge.edu")));
});

test("Account Creation Hierarchy: SuperAdmin->Principal/Teacher, Principal->Teacher, Delegated Teacher->Teacher, Non-delegated blocked", async () => {
  await seedHierarchy();
  const created = nowDate();
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const principalDb = testEnv.authenticatedContext(PRINCIPAL_UID, { email: PRINCIPAL_EMAIL, email_verified: true }).firestore();
  const delegatedTeacherDb = testEnv.authenticatedContext(DELEGATED_TEACHER_UID, { email: DELEGATED_TEACHER_EMAIL, email_verified: true }).firestore();
  const regularTeacherDb = testEnv.authenticatedContext(REGULAR_TEACHER_UID, { email: REGULAR_TEACHER_EMAIL, email_verified: true }).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_A_UID, { email: STUDENT_A_EMAIL, email_verified: true }).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID, { email: PARENT_EMAIL, email_verified: true }).firestore();

  const inviteDoc = (email, role, creatorUid, creatorRole, canCreateTeachers = false) => ({
    email,
    fullName: "Invite User",
    role,
    canCreateTeachers,
    schoolName: "Oakridge Smart Academy",
    gradeClass: "Grade 10",
    section: "A",
    studentCode: "CODE-1",
    linkedStudentIds: [],
    assignedClasses: [],
    createdByUserId: creatorUid,
    createdByRole: creatorRole,
    consumed: false,
    createdAt: created,
    updatedAt: created,
  });

  // SuperAdmin can invite Principal
  await assertSucceeds(saDb.collection("account_invites").doc("inv_princ").set(inviteDoc("p2@oakridge.edu", "PRINCIPAL", SUPER_ADMIN_UID, "SUPER_ADMIN", true)));
  // Principal can invite Teacher, CANNOT invite Principal or SuperAdmin
  await assertSucceeds(principalDb.collection("account_invites").doc("inv_t1").set(inviteDoc("tnew@oakridge.edu", "TEACHER", PRINCIPAL_UID, "PRINCIPAL", true)));
  await assertFails(principalDb.collection("account_invites").doc("inv_bad_p").set(inviteDoc("p3@oakridge.edu", "PRINCIPAL", PRINCIPAL_UID, "PRINCIPAL", true)));
  await assertFails(principalDb.collection("account_invites").doc("inv_bad_sa").set(inviteDoc("sa3@oakridge.edu", "SUPER_ADMIN", PRINCIPAL_UID, "PRINCIPAL", true)));

  // Teacher created by Principal (canCreateTeachers == true) CAN create another Teacher (with canCreateTeachers == false)
  await assertSucceeds(delegatedTeacherDb.collection("account_invites").doc("inv_t2").set(inviteDoc("tcolleague@oakridge.edu", "TEACHER", DELEGATED_TEACHER_UID, "TEACHER", false)));
  // Delegated Teacher CANNOT create Principals or elevate new Teacher to canCreateTeachers == true
  await assertFails(delegatedTeacherDb.collection("account_invites").doc("inv_t2_bad").set(inviteDoc("tcolleague2@oakridge.edu", "TEACHER", DELEGATED_TEACHER_UID, "TEACHER", true)));
  await assertFails(delegatedTeacherDb.collection("account_invites").doc("inv_p_bad").set(inviteDoc("pbad@oakridge.edu", "PRINCIPAL", DELEGATED_TEACHER_UID, "TEACHER", false)));

  // Regular Teacher (canCreateTeachers == false) CANNOT create another Teacher, CAN add Student
  await assertFails(regularTeacherDb.collection("account_invites").doc("inv_t3_bad").set(inviteDoc("t3@oakridge.edu", "TEACHER", REGULAR_TEACHER_UID, "TEACHER", false)));
  await assertSucceeds(regularTeacherDb.collection("account_invites").doc("inv_s1").set(inviteDoc("snew@oakridge.edu", "STUDENT", REGULAR_TEACHER_UID, "TEACHER", false)));

  // Student and Parent CANNOT create any accounts
  await assertFails(studentDb.collection("account_invites").doc("inv_s_bad").set(inviteDoc("s2@oakridge.edu", "STUDENT", STUDENT_A_UID, "STUDENT", false)));
  await assertFails(parentDb.collection("account_invites").doc("inv_par_bad").set(inviteDoc("s3@oakridge.edu", "STUDENT", PARENT_UID, "PARENT", false)));

  // No user can change their own role
  await assertFails(regularTeacherDb.collection("users").doc(REGULAR_TEACHER_UID).update({ role: "PRINCIPAL", updatedAt: nowDate(-500) }));
  await assertFails(principalDb.collection("users").doc(PRINCIPAL_UID).update({ role: "SUPER_ADMIN", updatedAt: nowDate(-500) }));
});

test("Student 5-Photo Face Registration & Attendance Isolation", async () => {
  await seedHierarchy();
  const created = nowDate();
  const teacherDb = testEnv.authenticatedContext(REGULAR_TEACHER_UID, { email: REGULAR_TEACHER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A_UID, { email: STUDENT_A_EMAIL, email_verified: true }).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID, { email: PARENT_EMAIL, email_verified: true }).firestore();

  // Must have exactly 5 face encodings; 3 encodings fails
  await assertFails(
    teacherDb.collection("student_profiles").doc("sp_alice").set({
      studentUserId: STUDENT_A_UID,
      fullName: "Alice Rivera",
      rollNumber: "104",
      gradeClass: "Grade 10",
      section: "A",
      parentName: "Elena Rivera",
      parentEmail: PARENT_EMAIL,
      parentPhone: "555-0104",
      faceEncodings: ["0.1,0.2,0.3", "0.2,0.3,0.4", "0.3,0.4,0.5"],
      facePhotoCount: 3,
      registeredByUserId: REGULAR_TEACHER_UID,
      registeredByRole: "TEACHER",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5 face encodings succeeds
  await assertSucceeds(
    teacherDb.collection("student_profiles").doc("sp_alice").set({
      studentUserId: STUDENT_A_UID,
      fullName: "Alice Rivera",
      rollNumber: "104",
      gradeClass: "Grade 10",
      section: "A",
      parentName: "Elena Rivera",
      parentEmail: PARENT_EMAIL,
      parentPhone: "555-0104",
      faceEncodings: ["0.1,0.2,0.3", "0.2,0.3,0.4", "0.3,0.4,0.5", "0.4,0.5,0.6", "0.5,0.6,0.7"],
      facePhotoCount: 5,
      registeredByUserId: REGULAR_TEACHER_UID,
      registeredByRole: "TEACHER",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student cannot register faces
  await assertFails(
    aliceDb.collection("student_profiles").doc("sp_hack").set({
      studentUserId: STUDENT_A_UID,
      fullName: "Hack",
      rollNumber: "999",
      gradeClass: "Grade 10",
      section: "A",
      parentName: "Parent",
      parentEmail: PARENT_EMAIL,
      parentPhone: "555-0000",
      faceEncodings: ["1", "2", "3", "4", "5"],
      facePhotoCount: 5,
      registeredByUserId: STUDENT_A_UID,
      registeredByRole: "TEACHER",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Teacher marks attendance; Student & linked Parent can read, Student/Parent cannot write
  await assertSucceeds(
    teacherDb.collection("attendance").doc("att_1").set({
      studentProfileId: "sp_alice",
      studentUserId: STUDENT_A_UID,
      studentName: "Alice Rivera",
      studentCode: "104",
      gradeClass: "Grade 10",
      subject: "Mathematics",
      status: "PRESENT",
      confidence: 0.97,
      verificationMethod: "FACE_RECOGNITION",
      markedByUserId: REGULAR_TEACHER_UID,
      markedByName: "Mr. Kim",
      dateLabel: "2026-12-04",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.collection("student_profiles").where("__name__", "in", ["sp_alice"]).get());
  await assertSucceeds(parentDb.collection("student_profiles").where("__name__", "in", ["sp_alice"]).get());
  await assertSucceeds(aliceDb.collection("attendance").doc("att_1").get());
  await assertSucceeds(parentDb.collection("attendance").doc("att_1").get());
  await assertFails(
    aliceDb.collection("attendance").doc("att_2").set({
      studentProfileId: "sp_alice",
      studentUserId: STUDENT_A_UID,
      studentName: "Alice Rivera",
      studentCode: "104",
      gradeClass: "Grade 10",
      subject: "Mathematics",
      status: "PRESENT",
      confidence: 0.99,
      verificationMethod: "FACE_RECOGNITION",
      markedByUserId: STUDENT_A_UID,
      markedByName: "Alice Rivera",
      dateLabel: "2026-12-04",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("SuperAdmin exclusive powers: delete user, reset vault, security settings; Principal cannot delete or alter security settings", async () => {
  await seedHierarchy();
  const created = nowDate();
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const principalDb = testEnv.authenticatedContext(PRINCIPAL_UID, { email: PRINCIPAL_EMAIL, email_verified: true }).firestore();

  // Principal cannot delete users or edit school_settings
  await assertFails(principalDb.collection("users").doc(REGULAR_TEACHER_UID).delete());
  await assertFails(
    principalDb.collection("school_settings").doc("default").set({
      schoolName: "Oakridge",
      academicTerm: "Fall 2026",
      faceMatchThreshold: 0.85,
      allowSelfRegistration: false,
      updatedByUserId: PRINCIPAL_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // SuperAdmin can update school_settings and delete non-bootstrapped accounts
  await assertSucceeds(
    saDb.collection("school_settings").doc("default").set({
      schoolName: "Oakridge Smart Academy",
      academicTerm: "Fall 2026",
      faceMatchThreshold: 0.88,
      allowSelfRegistration: true,
      updatedByUserId: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(saDb.collection("users").doc(STUDENT_B_UID).delete());
  // Bootstrapped SuperAdmin cannot be deleted
  await assertFails(saDb.collection("users").doc(SUPER_ADMIN_UID).delete());
});

test("StudentProfile editing, Vault rotation/lockout fields, Teacher delegation policy, and Lost->Claimed->Returned workflow", async () => {
  await seedHierarchy();
  const created = nowDate();
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, { email: SUPER_ADMIN_EMAIL, email_verified: true }).firestore();
  const delegatedTeacherDb = testEnv.authenticatedContext(DELEGATED_TEACHER_UID, { email: DELEGATED_TEACHER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(STUDENT_A_UID, { email: STUDENT_A_EMAIL, email_verified: true }).firestore();

  // Super Admin configures vault with mustChangePassword = true & updates failedAttempts
  await assertSucceeds(
    saDb.collection("admin_security").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      passwordHash: "a".repeat(64),
      salt: "b".repeat(32),
      mustChangePassword: true,
      failedAttempts: 0,
      lockedUntilMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    saDb.collection("admin_security").doc(SUPER_ADMIN_UID).update({
      failedAttempts: 5,
      lockedUntilMs: Date.now() + 300000,
      updatedAt: nowDate(-500),
    })
  );

  // Teacher registers StudentProfile with faceMetadata & later edits parent/class info
  await assertSucceeds(
    delegatedTeacherDb.collection("student_profiles").doc("sp_alice").set({
      studentUserId: STUDENT_A_UID,
      fullName: "Alice Rivera",
      rollNumber: "104",
      gradeClass: "Grade 10",
      section: "A",
      parentName: "Elena Rivera",
      parentEmail: PARENT_EMAIL,
      parentPhone: "555-0104",
      faceEncodings: ["1", "2", "3", "4", "5"],
      facePhotoCount: 5,
      faceMetadata: "CAMERA_5_ANGLE|avgQuality=92%",
      faceRegisteredAt: created,
      registeredByUserId: DELEGATED_TEACHER_UID,
      registeredByRole: "TEACHER",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    delegatedTeacherDb.collection("student_profiles").doc("sp_alice").update({
      section: "B",
      parentPhone: "555-0199",
      updatedAt: nowDate(-500),
    })
  );

  // System policy disabling teacher delegation blocks delegated teacher invites
  await assertSucceeds(
    saDb.collection("school_settings").doc("default").set({
      schoolName: "Oakridge Smart Academy",
      academicTerm: "Fall 2026",
      faceMatchThreshold: 0.85,
      allowSelfRegistration: true,
      allowTeacherDelegationPolicy: false,
      updatedByUserId: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    delegatedTeacherDb.collection("account_invites").doc("inv_blocked_policy").set({
      email: "blocked@oakridge.edu",
      fullName: "Blocked Colleague",
      role: "TEACHER",
      canCreateTeachers: false,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "Grade 10",
      section: "A",
      studentCode: "T-99",
      linkedStudentIds: [],
      assignedClasses: [],
      createdByUserId: DELEGATED_TEACHER_UID,
      createdByRole: "TEACHER",
      consumed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Lost & Found lifecycle: LOST -> CLAIMED (with verification) -> RETURNED (by Staff/Reporter)
  await assertSucceeds(
    aliceDb.collection("lost_found").doc("lf_1").set({
      reporterUserId: STUDENT_A_UID,
      reporterName: "Alice Rivera",
      title: "Blue TI-84 Calculator",
      description: "Initials AR etched on back",
      category: "ELECTRONICS",
      location: "Physics Lab",
      itemType: "FOUND",
      status: "FOUND",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    delegatedTeacherDb.collection("lost_found").doc("lf_1").update({
      status: "CLAIMED",
      claimedByName: "Bob Chen",
      claimVerificationNote: "Matched serial sticker & initials",
      verifiedByUserId: DELEGATED_TEACHER_UID,
      verifiedByName: "Ms. Patel",
      updatedAt: nowDate(-500),
    })
  );
  await assertSucceeds(
    delegatedTeacherDb.collection("lost_found").doc("lf_1").update({
      status: "RETURNED",
      claimVerificationNote: "Signed handoff sheet at Front Desk",
      verifiedByUserId: DELEGATED_TEACHER_UID,
      verifiedByName: "Ms. Patel",
      updatedAt: nowDate(-200),
    })
  );
});

test("Permanent Super Admin (Neuroforge3@gmail.com) is blocked from creating as Student/Pending and auto-migrates stale Student/Pending docs", async () => {
  const created = nowDate(-5000);
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Attempting to register Neuroforge3@gmail.com as STUDENT/PENDING must fail
  await assertFails(
    saDb.collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      fullName: "Neuroforge",
      email: SUPER_ADMIN_EMAIL,
      role: "STUDENT",
      status: "PENDING",
      createdByUserId: SUPER_ADMIN_UID,
      createdByRole: "SELF",
      canCreateTeachers: false,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "Grade 10",
      section: "A",
      studentCode: "EDU-1234",
      linkedStudentIds: [],
      assignedClasses: [],
      faceEnrolled: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Simulate legacy corrupted record where neuroforge3@gmail.com (lowercase) was stuck as STUDENT/PENDING
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      fullName: "Neuroforge",
      email: "neuroforge3@gmail.com",
      role: "STUDENT",
      status: "PENDING",
      createdByUserId: SUPER_ADMIN_UID,
      createdByRole: "SELF",
      canCreateTeachers: false,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "Grade 10",
      section: "A",
      studentCode: "EDU-1234",
      linkedStudentIds: [],
      assignedClasses: [],
      faceEnrolled: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  // Auto-migration from STUDENT/PENDING & lowercase email -> ACTIVE SUPER_ADMIN succeeds
  await assertSucceeds(
    saDb.collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      fullName: "Neuroforge SuperAdmin",
      email: SUPER_ADMIN_EMAIL,
      role: "SUPER_ADMIN",
      status: "ACTIVE",
      createdByUserId: SUPER_ADMIN_UID,
      createdByRole: "SYSTEM",
      canCreateTeachers: true,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "System",
      section: "All",
      studentCode: "SA-001",
      linkedStudentIds: [],
      assignedClasses: [],
      faceEnrolled: false,
      createdAt: created,
      updatedAt: nowDate(-100),
    })
  );

  // Invites targeting permanent Super Admin emails are rejected
  await assertFails(
    saDb.collection("account_invites").doc("inv_downgrade_sa").set({
      email: "neuroforge3@gmail.com",
      fullName: "Downgrade Attempt",
      role: "STUDENT",
      canCreateTeachers: false,
      schoolName: "Oakridge Smart Academy",
      gradeClass: "Grade 10",
      section: "A",
      studentCode: "STU-1",
      linkedStudentIds: [],
      assignedClasses: [],
      createdByUserId: SUPER_ADMIN_UID,
      createdByRole: "SUPER_ADMIN",
      consumed: false,
      createdAt: nowDate(-100),
      updatedAt: nowDate(-100),
    })
  );
});



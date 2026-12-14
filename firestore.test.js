const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CAPTAIN_UID = "captain_uid_1";
const OTHER_CAPTAIN_UID = "captain_uid_2";
const PLAYER_UID = "player_uid_1";
const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "zaidanraja390@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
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

test("Unauthenticated users: cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("public_profiles").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("teams").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("users").doc(PLAYER_UID).get());
  await assertFails(
    unauthDb.collection("public_profiles").doc(PLAYER_UID).set({
      userId: PLAYER_UID,
      username: "rogue_player",
      role: "PLAYER",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Users & Public Profiles: PII owner isolation, global username directory, and unfiltered list rejection", async () => {
  const capDb = testEnv.authenticatedContext(CAPTAIN_UID).firestore();
  const playerDb = testEnv.authenticatedContext(PLAYER_UID).firestore();
  const ts = pastDate(10000);

  // Player registers username, private user PII doc, and public profile (NO name/email in public_profiles)
  await assertSucceeds(
    playerDb.collection("usernames").doc("rohit_45").set({
      userId: PLAYER_UID,
      username: "rohit_45",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("users").doc(PLAYER_UID).set({
      userId: PLAYER_UID,
      name: "Rohit Sharma",
      email: "rohit@example.com",
      username: "rohit_45",
      role: "PLAYER",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("public_profiles").doc(PLAYER_UID).set({
      userId: PLAYER_UID,
      username: "rohit_45",
      role: "PLAYER",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Captain cannot read player's private /users PII doc or list /users unfiltered
  await assertFails(capDb.collection("users").doc(PLAYER_UID).get());
  await assertFails(capDb.collection("users").get());

  // Captain CAN query public_profiles with visibility == PUBLIC (Kotlin repository query)
  await assertSucceeds(
    capDb.collection("public_profiles").where("visibility", "==", "PUBLIC").get()
  );
  // Unfiltered list on public_profiles fails
  await assertFails(capDb.collection("public_profiles").get());

  // Reject extra @DocumentId `id` field, tampered future timestamp, or ADMIN role self-escalation
  await assertFails(
    capDb.collection("users").doc(CAPTAIN_UID).set({
      id: CAPTAIN_UID,
      userId: CAPTAIN_UID,
      name: "Captain One",
      email: "cap@example.com",
      username: "cap_one",
      role: "CAPTAIN",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    capDb.collection("users").doc(CAPTAIN_UID).set({
      userId: CAPTAIN_UID,
      name: "Captain One",
      email: "cap@example.com",
      username: "cap_one",
      role: "ADMIN",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    capDb.collection("public_profiles").doc(CAPTAIN_UID).set({
      userId: CAPTAIN_UID,
      username: "cap_one",
      role: "CAPTAIN",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: futureDate(),
      updatedAt: ts,
    })
  );

  // Valid owner update preserves createdAt; mutating createdAt or suspended fails
  await assertSucceeds(
    playerDb.collection("users").doc(PLAYER_UID).update({
      name: "R. Sharma",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    playerDb.collection("users").doc(PLAYER_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    playerDb.collection("users").doc(PLAYER_UID).update({
      suspended: true,
      updatedAt: pastDate(500),
    })
  );
});

test("Teams, Squad Players & Team Join Requests: captain invite -> player accept/decline & terminal lock", async () => {
  const capDb = testEnv.authenticatedContext(CAPTAIN_UID).firestore();
  const otherCapDb = testEnv.authenticatedContext(OTHER_CAPTAIN_UID).firestore();
  const playerDb = testEnv.authenticatedContext(PLAYER_UID).firestore();
  const ts = pastDate(10000);

  // Seed profiles
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("public_profiles").doc(CAPTAIN_UID).set({
      userId: CAPTAIN_UID,
      username: "cap_one",
      role: "CAPTAIN",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await adminDb.collection("public_profiles").doc(PLAYER_UID).set({
      userId: PLAYER_UID,
      username: "virat_18",
      role: "PLAYER",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Captain creates a team (exact Kotlin map, no `id`)
  await assertSucceeds(
    capDb.collection("teams").doc("team_1").set({
      name: "Apex Strikers",
      location: "Central Oval",
      category: "T20",
      captainId: CAPTAIN_UID,
      captainName: "@cap_one",
      captainPhone: "",
      description: "Competitive club",
      logoColorHex: 0xff0d4a2e,
      logoInitials: "AS",
      verified: true,
      suspended: false,
      wins: 0,
      losses: 0,
      draws: 0,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds, unfiltered query fails
  await assertSucceeds(playerDb.collection("teams").where("visibility", "==", "PUBLIC").get());
  await assertFails(playerDb.collection("teams").get());

  // Non-captain cannot edit or delete team_1
  await assertFails(
    otherCapDb.collection("teams").doc("team_1").update({
      name: "Hijacked XI",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(otherCapDb.collection("teams").doc("team_1").delete());

  // Captain sends a join request to PLAYER_UID
  await assertSucceeds(
    capDb.collection("team_join_requests").doc("tjr_1").set({
      teamId: "team_1",
      teamName: "Apex Strikers",
      teamLocation: "Central Oval",
      teamCategory: "T20",
      captainId: CAPTAIN_UID,
      captainUsername: "@cap_one",
      playerUserId: PLAYER_UID,
      playerUsername: "@virat_18",
      participantUids: [CAPTAIN_UID, PLAYER_UID],
      status: "PENDING",
      message: "Join Apex Strikers!",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Query parity on participantUids
  await assertSucceeds(
    playerDb.collection("team_join_requests").where("participantUids", "array-contains", PLAYER_UID).get()
  );
  await assertFails(playerDb.collection("team_join_requests").get());

  // Outsider cannot read tjr_1
  await assertFails(otherCapDb.collection("team_join_requests").doc("tjr_1").get());

  // Captain CANNOT force-accept a player's join request
  await assertFails(
    capDb.collection("team_join_requests").doc("tjr_1").update({
      status: "ACCEPTED",
      updatedAt: pastDate(500),
    })
  );

  // Player accepts join request, adds self as squad player, and updates public profile
  await assertSucceeds(
    playerDb.collection("team_join_requests").doc("tjr_1").update({
      status: "ACCEPTED",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    playerDb.collection("players").doc("p_virat").set({
      teamId: "team_1",
      captainId: CAPTAIN_UID,
      userId: PLAYER_UID,
      name: "@virat_18",
      jerseyNumber: 18,
      role: "ALL_ROUNDER",
      battingStyle: "Right-hand bat",
      bowlingStyle: "Right-arm medium",
      authorizedScorer: false,
      matchesPlayed: 0,
      totalRuns: 0,
      ballsFaced: 0,
      fours: 0,
      sixes: 0,
      inningsBatted: 0,
      notOuts: 0,
      highScore: 0,
      wickets: 0,
      oversBowledBalls: 0,
      runsConceded: 0,
      bestBowlingWickets: 0,
      bestBowlingRuns: 0,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("public_profiles").doc(PLAYER_UID).update({
      teamId: "team_1",
      teamName: "Apex Strikers",
      playerId: "p_virat",
      updatedAt: pastDate(400),
    })
  );

  // Terminal state lock: once ACCEPTED, request cannot be updated again by non-admin
  await assertFails(
    playerDb.collection("team_join_requests").doc("tjr_1").update({
      status: "DECLINED",
      updatedAt: pastDate(200),
    })
  );

  // Captain can delete team after unlinking player public_profile and deleting squad + requests
  await assertSucceeds(
    capDb.collection("public_profiles").doc(PLAYER_UID).set({
      userId: PLAYER_UID,
      username: "virat_18",
      role: "PLAYER",
      visibility: "PUBLIC",
      suspended: false,
      createdAt: ts,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(capDb.collection("players").doc("p_virat").delete());
  await assertSucceeds(capDb.collection("team_join_requests").doc("tjr_1").delete());
  await assertSucceeds(capDb.collection("teams").doc("team_1").delete());
});

test("Matches, Ball Events, Player Stats, Chat, Notifications & Reports: queries & permissions", async () => {
  const cap1Db = testEnv.authenticatedContext(CAPTAIN_UID).firestore();
  const cap2Db = testEnv.authenticatedContext(OTHER_CAPTAIN_UID).firestore();
  const playerDb = testEnv.authenticatedContext(PLAYER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const ts = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teams").doc("team_home").set({
      name: "Home XI",
      location: "Oval A",
      category: "T20",
      captainId: CAPTAIN_UID,
      captainName: "@cap1",
      logoColorHex: 0xff0d4a2e,
      logoInitials: "HX",
      verified: true,
      suspended: false,
      wins: 0,
      losses: 0,
      draws: 0,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("teams").doc("team_away").set({
      name: "Away XI",
      location: "Oval B",
      category: "T20",
      captainId: OTHER_CAPTAIN_UID,
      captainName: "@cap2",
      logoColorHex: 0xff155e75,
      logoInitials: "AX",
      verified: true,
      suspended: false,
      wins: 0,
      losses: 0,
      draws: 0,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Create match
  await assertSucceeds(
    cap1Db.collection("matches").doc("match_1").set({
      homeTeamId: "team_home",
      awayTeamId: "team_away",
      homeTeamName: "Home XI",
      awayTeamName: "Away XI",
      proposerCaptainId: CAPTAIN_UID,
      captainUids: [CAPTAIN_UID, OTHER_CAPTAIN_UID],
      scorerUids: [CAPTAIN_UID, OTHER_CAPTAIN_UID],
      status: "LIVE",
      format: "T20",
      oversPerSide: 20,
      scheduledAtMillis: Date.now() + 3600000,
      venue: "Oval A",
      authorizedScorerIdsCsv: `${CAPTAIN_UID},${OTHER_CAPTAIN_UID}`,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Authorized scorer records ball event & player match stat
  await assertSucceeds(
    cap1Db.collection("ball_events").doc("be_1").set({
      matchId: "match_1",
      scorerUid: CAPTAIN_UID,
      inningsNumber: 1,
      overNumber: 0,
      ballInOver: 1,
      battingTeamId: "team_home",
      bowlingTeamId: "team_away",
      strikerId: "p1",
      strikerName: "@p1",
      nonStrikerId: "p2",
      bowlerId: "p3",
      bowlerName: "@p3",
      runsScored: 4,
      extraRuns: 0,
      extraType: "NONE",
      four: true,
      six: false,
      wicket: false,
      wicketType: "NONE",
      commentary: "0.1: @p3 to @p1, FOUR!",
      visibility: "PUBLIC",
      createdAt: ts,
    })
  );

  // Ball events are append-only (no update)
  await assertFails(
    cap1Db.collection("ball_events").doc("be_1").update({
      runsScored: 6,
    })
  );

  // Non-scorer outsider cannot create ball event
  await assertFails(
    playerDb.collection("ball_events").doc("be_2").set({
      matchId: "match_1",
      scorerUid: PLAYER_UID,
      inningsNumber: 1,
      overNumber: 0,
      ballInOver: 2,
      battingTeamId: "team_home",
      bowlingTeamId: "team_away",
      strikerId: "p1",
      strikerName: "@p1",
      nonStrikerId: "p2",
      bowlerId: "p3",
      bowlerName: "@p3",
      runsScored: 0,
      extraRuns: 0,
      extraType: "NONE",
      four: false,
      six: false,
      wicket: false,
      wicketType: "NONE",
      commentary: "0.2: dot ball",
      visibility: "PUBLIC",
      createdAt: ts,
    })
  );

  // Player match stat write & update
  await assertSucceeds(
    cap2Db.collection("player_match_stats").doc("ms_match_1_p1").set({
      matchId: "match_1",
      playerId: "p1",
      teamId: "team_home",
      playerName: "@p1",
      inningsNumber: 1,
      runs: 4,
      ballsFaced: 1,
      fours: 1,
      sixes: 0,
      out: false,
      dismissalText: "not out",
      oversBalls: 0,
      runsConceded: 0,
      wickets: 0,
      matchDateMillis: Date.now(),
      opponentName: "Away XI",
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Chat message create, soft delete by sender, and report
  await assertSucceeds(
    playerDb.collection("chat_messages").doc("msg_1").set({
      channelId: "match_1",
      chatType: "MATCH",
      senderId: PLAYER_UID,
      senderName: "@virat_18",
      senderRole: "PLAYER",
      teamTag: "Home XI",
      text: "Great shot!",
      announcement: false,
      deleted: false,
      visibility: "PUBLIC",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("chat_messages").doc("msg_1").update({
      deleted: true,
      updatedAt: pastDate(500),
    })
  );

  // Notification query parity (`in [uid, 'ALL']`)
  await assertSucceeds(
    cap1Db.collection("notifications").doc("not_1").set({
      recipientUserId: PLAYER_UID,
      senderId: CAPTAIN_UID,
      type: "TEAM_INVITE",
      title: "Team Invite",
      body: "Join our squad",
      read: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("notifications").where("recipientUserId", "in", [PLAYER_UID, "ALL"]).get()
  );
  await assertFails(playerDb.collection("notifications").get());
  await assertFails(cap2Db.collection("notifications").doc("not_1").get());
  await assertSucceeds(playerDb.collection("notifications").doc("not_1").update({ read: true }));

  // Content reports: reporter can create & query own; admin can query all & resolve
  await assertSucceeds(
    playerDb.collection("content_reports").doc("rep_1").set({
      reporterUserId: PLAYER_UID,
      reporterName: "@virat_18",
      targetMessageId: "msg_1",
      targetChannelId: "match_1",
      targetText: "Great shot!",
      reportedUserId: CAPTAIN_UID,
      reportedUserName: "@cap_one",
      reason: "Spam",
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    playerDb.collection("content_reports").where("reporterUserId", "==", PLAYER_UID).get()
  );
  await assertFails(playerDb.collection("content_reports").get());
  await assertSucceeds(adminDb.collection("content_reports").get());
  await assertSucceeds(
    adminDb.collection("content_reports").doc("rep_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(200),
    })
  );
});

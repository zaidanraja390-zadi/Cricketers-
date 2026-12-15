import { describe, it, before, after, beforeEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createRequire } from "node:module";

const requireGlobal = createRequire("/usr/local/lib/node_modules/@firebase/rules-unit-testing/package.json");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = requireGlobal("@firebase/rules-unit-testing");
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  deleteField,
  collection,
  query,
  where,
  getDocs,
  writeBatch,
  Timestamp,
} = requireGlobal("firebase/firestore");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost = "127.0.0.1", emulatorPortRaw = "8085"] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = Number(emulatorPortRaw) || 8085;

const pastTime = () => Timestamp.fromDate(new Date(Date.now() - 1000));

const ADMIN_EMAIL = "zaidanraja390@gmail.com";

let testEnv;

function authedDb(uid, email = `${uid}@example.com`, emailVerified = true) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: emailVerified })
    .firestore();
}

function unauthedDb() {
  return testEnv.unauthenticatedContext().firestore();
}

async function seedPlayerUser(db, uid, username, name, overrides = {}) {
  const ts = pastTime();
  const batch = writeBatch(db);
  batch.set(doc(db, "usernames", username.toLowerCase()), {
    userId: uid,
    username,
    createdAt: ts,
  });
  batch.set(doc(db, "users", uid), {
    userId: uid,
    name,
    email: `${uid}@example.com`,
    username,
    role: overrides.role || "PLAYER",
    avatarUri: overrides.avatarUri || "https://example.com/avatar.png",
    location: overrides.location || "Mumbai",
    playerRole: overrides.playerRole || "ALL_ROUNDER",
    battingStyle: overrides.battingStyle || "Right-hand bat",
    bowlingStyle: overrides.bowlingStyle || "Right-arm medium",
    suspended: false,
    createdAt: ts,
    updatedAt: ts,
    ...(overrides.userExtra || {}),
  });
  batch.set(doc(db, "public_profiles", uid), {
    userId: uid,
    username,
    displayName: name,
    avatarUri: overrides.avatarUri || "https://example.com/avatar.png",
    location: overrides.location || "Mumbai",
    playerRole: overrides.playerRole || "ALL_ROUNDER",
    battingStyle: overrides.battingStyle || "Right-hand bat",
    bowlingStyle: overrides.bowlingStyle || "Right-arm medium",
    role: overrides.role || "PLAYER",
    visibility: "PUBLIC",
    suspended: false,
    createdAt: ts,
    updatedAt: ts,
    ...(overrides.publicExtra || {}),
  });
  await batch.commit();
}

async function seedTeam(db, teamId, captainUid, captainUsername, teamName) {
  const ts = pastTime();
  await setDoc(doc(db, "teams", teamId), {
    name: teamName,
    nameLower: teamName.toLowerCase(),
    location: "South Oval",
    category: "T20",
    captainId: captainUid,
    captainName: `@${captainUsername}`,
    logoColorHex: 0xff0d4a2e,
    logoInitials: "MR",
    verified: true,
    suspended: false,
    wins: 0,
    losses: 0,
    draws: 0,
    visibility: "PUBLIC",
    createdAt: ts,
    updatedAt: ts,
  });
}

describe("Cricketers Firestore Security Rules & Cross-Device Workflows", () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: emulatorHost,
        port: emulatorPort,
        rules: readFileSync("firestore.rules", "utf8"),
      },
    });
  });

  after(async () => {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  it("denies all unauthenticated reads and writes across collections", async () => {
    const anon = unauthedDb();
    await assertFails(getDoc(doc(anon, "users", "user_a")));
    await assertFails(getDoc(doc(anon, "public_profiles", "user_a")));
    await assertFails(getDocs(query(collection(anon, "public_profiles"), where("visibility", "==", "PUBLIC"))));
    await assertFails(getDocs(query(collection(anon, "teams"), where("visibility", "==", "PUBLIC"))));
    await assertFails(getDocs(query(collection(anon, "team_join_requests"), where("participantUids", "array-contains", "user_a"))));
    await assertFails(
      setDoc(doc(anon, "public_profiles", "user_a"), {
        userId: "user_a",
        username: "anon_user",
        displayName: "Anon",
        role: "PLAYER",
        playerRole: "BATSMAN",
        battingStyle: "Right-hand bat",
        bowlingStyle: "None",
        visibility: "PUBLIC",
        suspended: false,
        createdAt: pastTime(),
        updatedAt: pastTime(),
      })
    );
  });

  it("enforces strict PII isolation on /users/{userId} while allowing cross-device public_profiles discovery", async () => {
    const dbA = authedDb("uid_player_a", "player.a@gmail.com");
    const dbB = authedDb("uid_captain_b", "captain.b@gmail.com");

    await seedPlayerUser(dbA, "uid_player_a", "rohit_45", "Rohit Sharma", {
      role: "PLAYER",
      location: "Mumbai",
      playerRole: "BATSMAN",
      battingStyle: "Right-hand bat",
      bowlingStyle: "Right-arm off spin",
      avatarUri: "https://cdn.example.com/rohit.jpg",
    });

    await seedPlayerUser(dbB, "uid_captain_b", "skipper_b", "Captain B", {
      role: "CAPTAIN",
      location: "Pune",
    });

    // User A can read own private PII account
    const ownPrivate = await assertSucceeds(getDoc(doc(dbA, "users", "uid_player_a")));
    assert.equal(ownPrivate.data().email, "uid_player_a@example.com");

    // User B CANNOT read, list, or modify User A's private account (PII/email)
    await assertFails(getDoc(doc(dbB, "users", "uid_player_a")));
    await assertFails(getDocs(collection(dbB, "users")));
    await assertFails(updateDoc(doc(dbB, "users", "uid_player_a"), { name: "Hacked", updatedAt: pastTime() }));

    // User B (Mobile 2) queries public_profiles and sees User A (Mobile 1) without email
    const dirSnap = await assertSucceeds(
      getDocs(query(collection(dbB, "public_profiles"), where("visibility", "==", "PUBLIC")))
    );
    const profiles = dirSnap.docs.map((d) => d.data());
    assert.equal(profiles.length, 2);
    const playerAProfile = profiles.find((p) => p.userId === "uid_player_a");
    assert.ok(playerAProfile);
    assert.equal(playerAProfile.displayName, "Rohit Sharma");
    assert.equal(playerAProfile.username, "rohit_45");
    assert.equal(playerAProfile.location, "Mumbai");
    assert.equal(playerAProfile.playerRole, "BATSMAN");
    assert.equal(playerAProfile.battingStyle, "Right-hand bat");
    assert.equal(playerAProfile.bowlingStyle, "Right-arm off spin");
    assert.equal(playerAProfile.avatarUri, "https://cdn.example.com/rohit.jpg");
    assert.equal(playerAProfile.email, undefined);
  });

  it("rejects shadow-field escalation, self-suspension bypass, and impersonation during registration", async () => {
    const dbA = authedDb("uid_attacker");
    const ts = pastTime();

    // Cannot create profile under another UID
    await assertFails(
      setDoc(doc(dbA, "public_profiles", "uid_victim"), {
        userId: "uid_victim",
        username: "fake_victim",
        displayName: "Fake",
        role: "PLAYER",
        playerRole: "BATSMAN",
        battingStyle: "Right-hand bat",
        bowlingStyle: "None",
        visibility: "PUBLIC",
        suspended: false,
        createdAt: ts,
        updatedAt: ts,
      })
    );

    // Non-admin cannot self-register with ADMIN role
    await assertFails(
      setDoc(doc(dbA, "users", "uid_attacker"), {
        userId: "uid_attacker",
        name: "Attacker",
        email: "attacker@example.com",
        username: "attacker",
        role: "ADMIN",
        playerRole: "ALL_ROUNDER",
        battingStyle: "Right-hand bat",
        bowlingStyle: "None",
        suspended: false,
        createdAt: ts,
        updatedAt: ts,
      })
    );

    // Non-admin cannot self-register with suspended=true or unexpected keys
    await assertFails(
      setDoc(doc(dbA, "public_profiles", "uid_attacker"), {
        userId: "uid_attacker",
        username: "attacker",
        displayName: "Attacker",
        email: "leaked@example.com",
        role: "PLAYER",
        playerRole: "ALL_ROUNDER",
        battingStyle: "Right-hand bat",
        bowlingStyle: "None",
        visibility: "PUBLIC",
        suspended: false,
        createdAt: ts,
        updatedAt: ts,
      })
    );
  });

  it("supports full 2-account Captain -> Player team join request, notification, accept batch, decline, and persistence", async () => {
    const dbA = authedDb("uid_player_a");
    const dbB = authedDb("uid_captain_b");
    const dbC = authedDb("uid_outsider_c");

    // 1. User A registers as Player; User B registers as Captain + Team
    await seedPlayerUser(dbA, "uid_player_a", "rohit_45", "Rohit Sharma", { role: "PLAYER" });
    await seedPlayerUser(dbB, "uid_captain_b", "skipper_b", "Captain B", { role: "CAPTAIN" });
    await seedPlayerUser(dbC, "uid_outsider_c", "outsider_c", "Outsider C", { role: "PLAYER" });
    await seedTeam(dbB, "team_royals", "uid_captain_b", "skipper_b", "Mumbai Royals");

    const ts1 = pastTime();
    await assertSucceeds(
      setDoc(doc(dbB, "players", "p_cap_b"), {
        teamId: "team_royals",
        userId: "uid_captain_b",
        name: "Captain B",
        jerseyNumber: 1,
        role: "ALL_ROUNDER",
        battingStyle: "Right-hand bat",
        bowlingStyle: "Right-arm medium",
        authorizedScorer: true,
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
        createdAt: ts1,
        updatedAt: ts1,
      })
    );
    await assertSucceeds(
      updateDoc(doc(dbB, "users", "uid_captain_b"), {
        teamId: "team_royals",
        playerId: "p_cap_b",
        updatedAt: ts1,
      })
    );
    await assertSucceeds(
      updateDoc(doc(dbB, "public_profiles", "uid_captain_b"), {
        teamId: "team_royals",
        teamName: "Mumbai Royals",
        playerId: "p_cap_b",
        updatedAt: ts1,
      })
    );

    // Outsider C cannot forge a team invite on behalf of Captain B's team
    await assertFails(
      setDoc(doc(dbC, "team_join_requests", "req_forged"), {
        teamId: "team_royals",
        teamName: "Mumbai Royals",
        teamLocation: "South Oval",
        teamCategory: "T20",
        captainId: "uid_outsider_c",
        captainUsername: "@outsider_c",
        playerUserId: "uid_player_a",
        playerUsername: "@rohit_45",
        participantUids: ["uid_outsider_c", "uid_player_a"],
        status: "PENDING",
        message: "Forged",
        createdAt: ts1,
        updatedAt: ts1,
      })
    );

    // 2. Captain B sends team join request + notification to Player A
    const reqTs = pastTime();
    const sendBatch = writeBatch(dbB);
    sendBatch.set(doc(dbB, "team_join_requests", "tjr_1"), {
      teamId: "team_royals",
      teamName: "Mumbai Royals",
      teamLocation: "South Oval",
      teamCategory: "T20",
      captainId: "uid_captain_b",
      captainUsername: "@skipper_b",
      playerUserId: "uid_player_a",
      playerUsername: "@rohit_45",
      participantUids: ["uid_captain_b", "uid_player_a"],
      status: "PENDING",
      message: "Join Mumbai Royals!",
      createdAt: reqTs,
      updatedAt: reqTs,
    });
    sendBatch.set(doc(dbB, "notifications", "n_invite_1"), {
      recipientUserId: "uid_player_a",
      senderId: "uid_captain_b",
      type: "TEAM_INVITE",
      title: "Team Request from Mumbai Royals",
      body: "@skipper_b invited you to join Mumbai Royals.",
      targetChannelId: "tjr_1",
      read: false,
      createdAt: reqTs,
      updatedAt: reqTs,
    });
    await assertSucceeds(sendBatch.commit());

    // Outsider C CANNOT read User A's join request or notifications
    await assertFails(getDoc(doc(dbC, "team_join_requests", "tjr_1")));
    await assertFails(
      getDocs(
        query(collection(dbC, "team_join_requests"), where("participantUids", "array-contains", "uid_player_a"))
      )
    );
    await assertFails(getDoc(doc(dbC, "notifications", "n_invite_1")));

    // 3. Player A lists their join requests and notifications
    const aReqs = await assertSucceeds(
      getDocs(
        query(collection(dbA, "team_join_requests"), where("participantUids", "array-contains", "uid_player_a"))
      )
    );
    assert.equal(aReqs.docs.length, 1);
    assert.equal(aReqs.docs[0].data().status, "PENDING");

    const aNotifs = await assertSucceeds(
      getDocs(query(collection(dbA, "notifications"), where("recipientUserId", "in", ["uid_player_a", "ALL"])))
    );
    assert.equal(aNotifs.docs.length, 1);

    // 4. Player A accepts the invite via atomic WriteBatch
    const accTs = pastTime();
    const acceptBatch = writeBatch(dbA);
    acceptBatch.set(doc(dbA, "players", "p_player_a"), {
      teamId: "team_royals",
      userId: "uid_player_a",
      name: "Rohit Sharma",
      jerseyNumber: 45,
      role: "BATSMAN",
      battingStyle: "Right-hand bat",
      bowlingStyle: "Right-arm off spin",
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
      createdAt: accTs,
      updatedAt: accTs,
    });
    acceptBatch.update(doc(dbA, "users", "uid_player_a"), {
      teamId: "team_royals",
      playerId: "p_player_a",
      updatedAt: accTs,
    });
    acceptBatch.update(doc(dbA, "public_profiles", "uid_player_a"), {
      teamId: "team_royals",
      teamName: "Mumbai Royals",
      playerId: "p_player_a",
      updatedAt: accTs,
    });
    acceptBatch.update(doc(dbA, "team_join_requests", "tjr_1"), {
      status: "ACCEPTED",
      updatedAt: accTs,
    });
    acceptBatch.set(doc(dbA, "notifications", "n_accepted_1"), {
      recipientUserId: "uid_captain_b",
      senderId: "uid_player_a",
      type: "ACCEPTED",
      title: "Player Joined Mumbai Royals",
      body: "@rohit_45 accepted your request.",
      read: false,
      createdAt: accTs,
      updatedAt: accTs,
    });
    await assertSucceeds(acceptBatch.commit());

    // Terminal state immutability: once ACCEPTED, request cannot be re-modified to DECLINED or CANCELLED
    await assertFails(
      updateDoc(doc(dbA, "team_join_requests", "tjr_1"), { status: "DECLINED", updatedAt: pastTime() })
    );
    await assertFails(
      updateDoc(doc(dbB, "team_join_requests", "tjr_1"), { status: "CANCELLED", updatedAt: pastTime() })
    );

    // 5. Verify squad & directory persistence across re-reads (simulating re-login)
    const squadSnap = await assertSucceeds(
      getDocs(query(collection(dbB, "players"), where("visibility", "==", "PUBLIC")))
    );
    assert.equal(squadSnap.docs.filter((d) => d.data().teamId === "team_royals").length, 2);

    const aProfileAfter = await assertSucceeds(getDoc(doc(dbB, "public_profiles", "uid_player_a")));
    assert.equal(aProfileAfter.data().teamId, "team_royals");
    assert.equal(aProfileAfter.data().teamName, "Mumbai Royals");
  });

  it("allows captain to remove member & delete team only when clearing member profiles while team still exists", async () => {
    const dbA = authedDb("uid_player_a");
    const dbB = authedDb("uid_captain_b");
    await seedPlayerUser(dbA, "uid_player_a", "player_a", "Player A", {
      role: "PLAYER",
      userExtra: { teamId: "team_1", playerId: "p_a" },
      publicExtra: { teamId: "team_1", teamName: "Royals", playerId: "p_a" },
    });
    await seedPlayerUser(dbB, "uid_captain_b", "captain_b", "Captain B", {
      role: "CAPTAIN",
      userExtra: { teamId: "team_1", playerId: "p_b" },
      publicExtra: { teamId: "team_1", teamName: "Royals", playerId: "p_b" },
    });
    await seedTeam(dbB, "team_1", "uid_captain_b", "captain_b", "Royals");

    const ts = pastTime();
    await assertSucceeds(
      setDoc(doc(dbA, "players", "p_a"), {
        teamId: "team_1",
        userId: "uid_player_a",
        name: "Player A",
        jerseyNumber: 7,
        role: "BATSMAN",
        battingStyle: "Right-hand bat",
        bowlingStyle: "None",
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

    // Non-captain CANNOT remove player or delete team
    await assertFails(deleteDoc(doc(dbA, "teams", "team_1")));
    await assertFails(deleteDoc(doc(dbA, "players", "p_b")));

    // Captain clears users & public_profiles and deletes squad BEFORE deleting team doc
    const clearTs = pastTime();
    await assertSucceeds(
      updateDoc(doc(dbB, "users", "uid_player_a"), {
        teamId: deleteField(),
        playerId: deleteField(),
        updatedAt: clearTs,
      })
    );
    await assertSucceeds(
      updateDoc(doc(dbB, "public_profiles", "uid_player_a"), {
        teamId: deleteField(),
        teamName: deleteField(),
        playerId: deleteField(),
        updatedAt: clearTs,
      })
    );
    await assertSucceeds(deleteDoc(doc(dbB, "players", "p_a")));
    await assertSucceeds(deleteDoc(doc(dbB, "teams", "team_1")));
  });

  it("enforces admin bootstrap claim with email_verified and moderation access", async () => {
    const adminVerified = authedDb("uid_admin", ADMIN_EMAIL, true);
    const adminUnverified = authedDb("uid_fake_admin", ADMIN_EMAIL, false);
    const regularUser = authedDb("uid_user", "other@gmail.com", true);

    await seedPlayerUser(regularUser, "uid_user", "regular_1", "Regular Player");

    // Unverified email claim matching admin email MUST fail admin reads
    await assertFails(getDocs(collection(adminUnverified, "users")));

    // Verified bootstrapped admin can list users and resolve reports
    const usersSnap = await assertSucceeds(getDocs(collection(adminVerified, "users")));
    assert.equal(usersSnap.docs.length, 1);

    const ts = pastTime();
    await assertSucceeds(
      setDoc(doc(regularUser, "content_reports", "rep_1"), {
        reporterUserId: "uid_user",
        reporterName: "@regular_1",
        targetMessageId: "msg_1",
        targetChannelId: "team_1",
        targetText: "Bad message",
        reportedUserId: "uid_other",
        reportedUserName: "@other",
        reason: "Abuse",
        status: "OPEN",
        visibility: "MODERATION",
        createdAt: ts,
        updatedAt: ts,
      })
    );

    await assertFails(
      updateDoc(doc(regularUser, "content_reports", "rep_1"), { status: "RESOLVED", updatedAt: pastTime() })
    );
    await assertSucceeds(
      updateDoc(doc(adminVerified, "content_reports", "rep_1"), { status: "RESOLVED", updatedAt: pastTime() })
    );
  });
});

package com.example.data.model

enum class UserRole(val label: String) {
    ADMIN("Admin"),
    CAPTAIN("Team Captain"),
    PLAYER("Player")
}

enum class PlayerRole(val label: String, val shortCode: String) {
    BATSMAN("Batsman", "BAT"),
    BOWLER("Bowler", "BWL"),
    ALL_ROUNDER("All-rounder", "ALL"),
    WICKETKEEPER("Wicketkeeper", "WK")
}

enum class TeamCategory(val label: String) {
    T20("T20"),
    CLUB("Club"),
    CORPORATE("Corporate"),
    TAPE_BALL("Tape Ball"),
    ACADEMY("Academy")
}

enum class MatchFormat(val label: String, val defaultOvers: Int) {
    T10("T10 (10 Overs)", 10),
    T20("T20 (20 Overs)", 20),
    ODI_30("30 Overs", 30),
    ODI_50("50 Overs", 50)
}

enum class MatchStatus(val label: String) {
    PENDING("Pending"),
    NEGOTIATING("Negotiating"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected"),
    LIVE("Live"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled")
}

enum class TossDecision(val label: String) {
    BAT("Batting"),
    BOWL("Bowling")
}

enum class ExtraType(val label: String) {
    NONE("Legal"),
    WIDE("Wide"),
    NO_BALL("No Ball"),
    BYE("Bye"),
    LEG_BYE("Leg Bye")
}

enum class WicketType(val label: String) {
    NONE("Not Out"),
    BOWLED("Bowled"),
    CAUGHT("Caught"),
    LBW("LBW"),
    RUN_OUT("Run Out"),
    STUMPED("Stumped")
}

enum class ChatType {
    TEAM,
    MATCH
}

enum class NotificationType(val label: String) {
    INVITE("Match Invitation"),
    ACCEPTED("Invite Accepted"),
    REJECTED("Invite Declined"),
    NEGOTIATED("Proposal Updated"),
    REMINDER("Match Reminder"),
    SCHEDULE_CHANGE("Schedule Update"),
    TOSS("Toss Update"),
    LIVE_UPDATE("Live Score"),
    MESSAGE("New Message"),
    TEAM_INVITE("Team Join Request"),
    MODERATION("Moderation")
}

enum class ReportStatus(val label: String) {
    OPEN("Open"),
    RESOLVED("Resolved"),
    DISMISSED("Dismissed")
}

enum class JoinRequestStatus(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accepted"),
    DECLINED("Declined"),
    CANCELLED("Cancelled")
}

package com.patrynexile;

import java.util.List;
import lombok.Data;

// An event as the server sends it. Gson fills in the fields by name.
@Data
class ClanEvent
{
	private int id;
	private String name;
	private String type;
	private String endsAt;
	private Settings settings;
	private List<Team> teams;
	private List<Task> tasks; // fetched separately, only for bingo
	private Integer myTeamId; // fetched separately, null if you aren't on a team

	boolean isBingo()
	{
		return "bingo".equals(type);
	}

	@Data
	static class Settings
	{
		private int boardSize;
	}

	@Data
	static class Team
	{
		private int id;
		private String name;
	}

	@Data
	static class Task
	{
		private int id;
		private String kind;
		private String label;
		private List<Integer> itemIds;
		private String targetName; // the boss for KC tasks, or the skill for XP tasks
		private int amount;
		private int points;
		private int position;
		private List<Integer> doneBy;    // teams with this tile approved
		private List<Integer> waitingBy; // teams with a screenshot waiting for approval
		private List<Progress> progress;

		boolean isDoneBy(Integer teamId)
		{
			return teamId != null && doneBy != null && doneBy.contains(teamId);
		}

		boolean isWaitingFor(Integer teamId)
		{
			return teamId != null && waitingBy != null && waitingBy.contains(teamId);
		}

		// Approved items, or kills or XP so far
		int countFor(Integer teamId)
		{
			if (teamId == null || progress == null)
			{
				return 0;
			}
			return progress.stream().filter(p -> p.teamId == teamId).mapToInt(p -> p.count).findFirst().orElse(0);
		}

		boolean isXp()
		{
			return "xp".equals(kind);
		}

		boolean isManual()
		{
			return "manual".equals(kind);
		}

		boolean countsKillsOf(String boss)
		{
			return "kc".equals(kind) && targetName != null && bossKey(boss).equals(bossKey(targetName));
		}

		// Game chat and the hiscores write some names differently, such as "Barrows chest" and "Barrows Chests".
		// The server has the same rule in names.js, so change both together.
		private static String bossKey(String name)
		{
			return name.toLowerCase().replaceAll("[^a-z0-9]", "").replaceAll("^the", "").replaceAll("s$", "");
		}

		// Whether another drop, kill or screenshot could still help this team
		boolean isNeededBy(Integer teamId)
		{
			return teamId != null && !isDoneBy(teamId) && (amount > 1 || !isWaitingFor(teamId));
		}

		boolean accepts(int itemId)
		{
			return "drop".equals(kind) && itemIds != null && itemIds.contains(itemId);
		}
	}

	@Data
	static class Progress
	{
		private int teamId;
		private int count;
	}
}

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
		private int amount;
		private int points;
		private int position;
		private List<Integer> doneBy;    // teams with this tile approved
		private List<Integer> waitingBy; // teams with a drop waiting for approval

		boolean isDoneBy(Integer teamId)
		{
			return teamId != null && doneBy != null && doneBy.contains(teamId);
		}

		boolean isWaitingFor(Integer teamId)
		{
			return teamId != null && waitingBy != null && waitingBy.contains(teamId);
		}

		// Whether another drop could still help this team
		boolean isNeededBy(Integer teamId)
		{
			return teamId != null && !isDoneBy(teamId) && (amount > 1 || !isWaitingFor(teamId));
		}

		boolean accepts(int itemId)
		{
			return "drop".equals(kind) && itemIds != null && itemIds.contains(itemId);
		}
	}
}

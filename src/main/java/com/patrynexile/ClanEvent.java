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
		private int points;
		private int position;
	}
}

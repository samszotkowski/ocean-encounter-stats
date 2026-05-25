package dev.blonks;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import javax.inject.Inject;
import dev.blonks.encounter.Encounter;
import dev.blonks.encounter.EncounterStats;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.http.api.RuneLiteAPI;
import static net.runelite.client.RuneLite.RUNELITE_DIR;

@Slf4j
@PluginDescriptor(
	name = "Ocean Encounter Stats"
)
public class OceanEncounterStatsPlugin extends Plugin
{
	@Inject
	private Client client;

	private static final File LOG_DIR = new File(RUNELITE_DIR, "ocean-encounters");
	private static final File LOG_FILE = new File(LOG_DIR, "encounters.log");

	@Getter
	private int ticksSinceLast;
	private int ticksWaitingToLog;
	private LocalPoint lastLocation;
	private boolean touchedLand;

	@Override
	protected void startUp()
	{
		ticksSinceLast = 0;
		ticksWaitingToLog = 0;
		lastLocation = null;
		touchedLand = false;
	}

	@Subscribe
	public void onGameTick(GameTick tick) {
		Player player = client.getLocalPlayer();
		if (player == null) return;
		int wvid = player.getWorldView().getId();
		if (wvid == WorldView.TOPLEVEL) {
			// timer paused on land: keep ticksSinceLast
			ticksWaitingToLog = 0;
			lastLocation = null;
			touchedLand = true;
			return;
		}

		WorldEntity we = client.getTopLevelWorldView().worldEntities().byIndex(wvid);
		LocalPoint currentLocation = we.getTargetLocation();
		if (!currentLocation.equals(lastLocation))
		{
			if (lastLocation != null) {
				ticksSinceLast++;
			}
			lastLocation = currentLocation;
		}
//		log.info("{}", ticksSinceLast);
	}

	@Subscribe
	public void onChatMessage(ChatMessage e)
	{
		if (e.getMessage().contains("ink stout:"))
		{
			ticksWaitingToLog = ticksSinceLast;
			ticksSinceLast = 0;
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGIN_SCREEN || e.getGameState() == GameState.HOPPING)
		{
			startUp();
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned e) {
		if (ticksWaitingToLog == 0) {
			return;
		}

		Encounter encounterType = null;
		switch (e.getNpc().getId())
		{
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_MAN1_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_MAN2_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_WOMAN1_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_WOMAN2_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_WOMAN3_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_WILSON_ADRIFT:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_RESCUE_DOG1_ADRIFT:
				encounterType = Encounter.CASTAWAY;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_BEGINNER:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_EASY:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_MEDIUM:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_HARD:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_ELITE:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CASKET_MASTER:
				encounterType = Encounter.CASKET;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTER_CLUE_TURTLE:
				encounterType = Encounter.TURTLE;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTERS_CLAM_OPEN:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_CLAM_PEARL:
				encounterType = Encounter.CLAM;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_WOOD:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_OAK:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_TEAK:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_MAHOGANY:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_CAMPHOR:
			case NpcID.SAILING_CHANCE_ENCOUNTER_LOST_GOODS_IRONWOOD:
				encounterType = Encounter.CRATE;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTERS_GLOW:
				encounterType = Encounter.GLOW;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTERS_WIND_HIGH:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_WIND_MED:
			case NpcID.SAILING_CHANCE_ENCOUNTERS_WIND_LOW:
				encounterType = Encounter.WIND;
				break;
			case NpcID.SAILING_CHANCE_ENCOUNTERS_OCEAN_MAN:
				encounterType = Encounter.MAN;
				break;
		}

		if (encounterType != null) {
			logEvent(encounterType);
			ticksWaitingToLog = 0;
			touchedLand = false;
		}
	}

	private void logEvent(Encounter encounterType)
	{
		EncounterStats stat = new EncounterStats(encounterType, ticksWaitingToLog, touchedLand);
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "Ocean Encounter", stat.toString(), "Ocean Encounter");

		LOG_DIR.mkdir();
		final String dataAsString = RuneLiteAPI.GSON.toJson(stat);
		log.info(dataAsString);
		try
		{
			final BufferedWriter file = new BufferedWriter(new FileWriter(LOG_FILE, true));
			file.append(dataAsString);
			file.newLine();
			file.close();
		}
		catch (IOException e)
		{
			log.warn("Error writing to file {}", LOG_FILE.getAbsolutePath());
		}
	}
}
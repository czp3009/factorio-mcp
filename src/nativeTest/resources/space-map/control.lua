-- Keep a clear walking lane and enough entities for a truncated query, independent of the seed.
script.on_init(function()
  local surface = game.surfaces[1]
  surface.request_to_generate_chunks({0, 0}, 2)
  surface.force_generate_chunk_requests()
  local tiles = {}
  for y = -6, 6 do
    for x = -6, 16 do
      tiles[#tiles + 1] = {name = "grass-1", position = {x, y}}
    end
  end
  surface.set_tiles(tiles)
  for _, entity in pairs(surface.find_entities{{-6, -6}, {17, 7}}) do
    if entity.valid then entity.destroy() end
  end
  for i = 1, 3 do
    assert(surface.create_entity{name = "wooden-chest", position = {i + 0.5, 3.5}, force = "player"})
  end
  game.forces.player.research_all_technologies()
end)

script.on_event(defines.events.on_player_created, function(event)
  local player = game.get_player(event.player_index)
  if not player.character then player.create_character() end
  assert(player.teleport({0, 0}, game.surfaces[1]))
end)

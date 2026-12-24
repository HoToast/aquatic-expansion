# Aquatic Expansion changelog

[Installation guide](README_en.md) · [中文更新日志](CHANGELOG_cn.md)

Versions are listed from newest to oldest. Each entry identifies the loaders supported by the release or tested candidate at the time.

## [v2.3.1 · Patrols, Predation and Majestic Angelfish](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.3.1)

Skeleton Fish now patrol open water and swim up or down to reach their destinations without circling in place. Mackerel now catch up with their school more quickly after swimming around obstacles. Seven predators wait longer after a successful hunt, and adult Majestic Angelfish have a larger body, a broader tail and a redrawn saddle pattern.

- After a kill, Groupers and Humphead Wrasse wait 60 seconds, Giant Groupers and Anglerfish wait 30 seconds, and Leopard Sharks, Sleeper Sharks and Coelacanths wait 40 seconds. Buckets preserve up to 60 seconds of remaining Grouper cooldown. Misses and bite intervals are unchanged.
- Adult Majestic Angelfish have a 15% larger body and an additional 12% increase in tail size. Juveniles, other variants and hitboxes are unchanged.

## [v2.3.0 · Deep-sea Exploration and Industry](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.3.0)

**December 23 update · still v2.3.0** — The Creative tab now lists full fuel tanks (10,000 FU) and oxygen tanks (12,000 OU) next to their empty counterparts. The Antarctic Toothfish has a new model and texture and rests closer to the ground when stranded. Replace the original JAR if you installed the first build.

Pilot the MAKO-01 across the reworked Midnight Zone. Search submarine wrecks for blueprints, stock up on fuel and oxygen, and steer clear of anchored mines.

- **Mechs and industry** — Equip each arm independently with a drill, hydraulic claw, alloy blade or autocannon. Fit thrusters and armor, then refill tanks at the Oil Refinery and Air Compressor. Mine Combustible Ice and build with 80 steel variants, including weathered and waxed finishes. Sea Platinum veins are richer and tools now harvest at Netherite tier.
- **Deep-sea exploration** — Find ridges, depressions and magma vents with downward bubble columns. Each eligible pelagic region has an 80% chance of passing its selection roll. Explore six submarine wreck layouts and abandoned minefields. Look for MAKO-01 blueprints in submarine control rooms and deep-sea research stations. Naval mines give a one-second warning and leave terrain intact.
- **Marine life** — Meet the Ghost Shark, Leopard Shark, Spotted Jellyfish, Immortal Jellyfish, Lion’s Mane Jellyfish and Giant Phantom Jellyfish. Predator diets, giant grouper and vanilla squid spawning, and sea bream saturation have changed. Marine Biologist now requires catching 22 species in buckets. Existing progress and completed advancements carry over.
- **Art and animation** — Updated five groupers, three parrotfish, the giant grouper, bluefin tuna, humphead wrasse, shortfin mako and anglerfish. Refined sea bream scale, swimming pitch and bioluminescent details. The MAKO-01 has a modeled cockpit, moving arms, lights and new sounds.

**Back up your world and update the server and all clients together.** New terrain generates in new chunks. Elevation may change abruptly at old chunk borders. Existing Sunken Polis structure references migrate on load. Update custom commands and data packs from `aquatic_expansion:atlantis_ruins` to `aquatic_expansion:sunken_polis` and check related tags.

## [v2.2.3 · Sunken Polis, marine life and controls](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.2.3)

**Back up your world and update the server and all clients together.**

- The underwater ruins formerly called Atlantis are now Sunken Polis. The Lost Past has a new description. Structure, template, loot table and advancement IDs stay the same in existing worlds.
- Regular chests in the domus, library, amphitheatre and palace each have a 30% chance to contain 3–6 extra Sea Drake Hides. Core chests are unchanged. Drakeskin armor now increases swimming speed by 15% per piece, up to 60% for a full set.
- Antarctic Toothfish stop hunting and flee for about five seconds when injured by a player. They no longer retaliate against players.
- Updated Sea Drake, Skeleton Fish, Blacktip Reef Shark and Lionfish models and textures. Sea Drakes now idle, crawl and turn on land. Six Angelfish variants have distinct juvenile appearances. Sea Bream have softer fin edges and Groupers appear larger.
- Spectral Wavebreaker waves from one throw damage each target at most once. Direct spirit hits and individual wave knockback still apply separately. Wavebreaker and Spirit Conjuration now support tagged tridents that use the shared throwing or Riptide mechanics.
- Left-click to fire, press R to start or cancel reloading, hold right-click to aim a rifle and press V to use the bayonet. Middle-click picks blocks again. The alternate G binding is temporarily disabled to avoid conflicts with Curios. You can mine with a tool in your main hand or left-click with an empty main hand to use an offhand pistol.

## [v2.2.2 · Bluefin Tuna, Snow Crabs, and Atlantis](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.2.2)

**Back up your world before upgrading. Raw and cooked King Crab Bodies will disappear without compensation.**

- Added Bluefin Tuna to the Pelagic Ocean and several other ocean biomes. They hunt six types of prey and flee when injured. Cook the steaks or use them raw to craft Fish Food. Tuna cannot be bucketed or bred with Fish Food.
- Hairtail spawn naturally again. About one in ten chunks qualify, subject to biome and water depth. Fishing for Hairtail in eligible biomes has no chunk restriction. Adjusted spawn and fishing weights for several species.
- Fish Food now works on Mackerel, Skipjack Tuna, and vanilla Salmon. Sturgeon no longer breed, but existing juveniles still grow up. Fixed breeding after a scare and hunting cooldowns lost on reload.
- Reworked King Crabs into Snow Crabs. Existing crabs, buckets, legs, spawn eggs, and capture progress carry over. Swimming Crabs and Brown Crabs are larger and slower. Updated Mackerel models, Sailfish death messages, and the hunger restored by whole cooked Grouper.
- Raw Anglerfish and Anglerfish Liver are temporarily unavailable through fishing. Both remain available as mob drops. Remove any custom treasure entries that use the `anglerfish` condition of `aquatic_expansion:ocean_treasure`.
- Raised five Atlantis buildings, added seven decorative ruins, and fixed seagrass support and water placement near the surface. Partially generated buildings continue with their original templates. Existing blocks stay in place.
- Adjusted the Cursed Coral Sword bubble column's range and hit detection. Wavebreaker once again deals damage in a full circle, with knockback limited to the forward 270° arc.

## v2.2.1 · Sea bream and fish food

[GitHub release](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.2.1) · Minecraft 1.20.1 with Forge and Minecraft 1.21.1 with NeoForge.

- Added Red, Black, and Gilthead Sea Bream. They spawn in seven ocean biomes and mangrove swamps. You can catch them in buckets, breed them, and cook them. Raw Sea Bream also joins the fishing pool in those seven ocean biomes. The Marine Biologist advancement now includes sea bream.
- Added Fish Food for nine breedable species. Combine one eligible aquatic plant, one Raw Oyster, and one eligible raw fish in any order to craft four portions.
- Reworked the Tiger Shark model, textures, and animations. Completed the Blue-barred and Dusky Parrotfish meshes. Sailfish now drop 2–4 raw fillets by default.
- Adjusted Skeleton Fish patrols, spawn conditions, and spawn weights. Reduced the Sea Drake spawn weight in the Midnight Zone. Oyster clusters can now form on stony shores, with a second check for a supporting surface after ore generation.
- Fixed floating kelp and unsupported coral fans in newly generated Atlantis ruins.
- A vanilla trident in the main hand now has one extra block of melee reach against entities. Wavebreaker covers a 270° arc centered on the direction you face. Shortened the Coral Sword and Cursed Coral Sword tooltips.

## v2.2.0 · Atlantis and Beneath the Blue

**Archived release** · Forge and NeoForge. These changes are included in v2.2.1.

- Added Beneath the Blue, a tab with 15 advancements for exploring ocean biomes and ruins, collecting marine life, and completing combat challenges at sea.
- Atlantis ruins now generate in warm and lukewarm waters. They come in four sizes and use 25 modular templates. Added Skeleton Fish and ruin guards. New ruins leave room for paths and building entrances.
- Added abandoned pirate camps along the coast and a personal event called Call of the Deep.
- Added Catfish, Sturgeon, and Parrotfish, along with buckets, spawn eggs, and food items. Updated several fish models and predator diets. Parrotfish droppings can be turned into White Sand. Added 13 building blocks made from White Sand and White Sandstone.
- Added the hostile Sea Drake, its drops, Drakeskin armor, and Dragon Fang Arrows. Added the Coral Sword, Cursed Coral Sword, and Rum.
- Updated trident melee combat and Channeling. Added Wavebreaker I–II, which produces a shockwave that reacts to the environment, and Spirit Conjuration I–III, which summons 3, 5, or 7 Spirit Tridents.

## v2.1.0 · Oyster clusters and life on the seafloor

[GitHub release](https://github.com/HoToast/aquatic-expansion/releases/tag/v2.1.0) · Minecraft 1.20.1 with Forge and Minecraft 1.21.1 with NeoForge.

- Added oyster clusters that attach to wood or stone. Each cluster holds 1–4 oysters and grows while waterlogged. Raw Oysters can be replanted, eaten, or cooked. Clusters generate within 64 blocks of shore at depths of 1–16 blocks.
- Added Swimming Crabs and Brown Crabs. They crawl, burrow into sand, breed, fit in buckets, and can be cooked. Both share a separate seafloor mob cap with Sea Urchins and King Crabs. The default cap is 15 for seafloor mobs and 50 for ambient water creatures.
- Adjusted Sea Urchin and King Crab spawn weights, group sizes, and predator diets. Existing Tiger Shark and Shortfin Mako Shark spawn entries now have a weight of 1 and a group size of one. Reduced the size of the Blacktip Reef Shark model.
- All six flintlock and rifle variants gained support for G and the middle mouse button. The vanilla F and F3+G shortcuts still work.
- Improved Pelagic Ocean detection and biome repairs in older chunks. Research stations now use separate placement checks for the Midnight Zone, vanilla deep oceans, and shallow oceans. Shallow sites also require a submerged roof and a suitable foundation.

## v2.0.0 · The Pelagic Ocean and the Midnight Zone

**Archived release** · Forge and NeoForge.

- Added the Pelagic Ocean and the Midnight Zone beneath it, with deep basins, continental slopes, and transitions around islands. Pressure suits and Potions of Merfolk protect against deep-water pressure.
- Added intact and abandoned research stations, whale falls, deep-sea fans, sponge clusters, and bone-eating worm colonies. Sponge clusters can be crafted into vanilla sponges.
- Added the Shortfin Mako Shark, Humphead Wrasse, Flashlight Fish, Giant Grouper, Coelacanth, and Sleeper Shark. Anglerfish moved to the Midnight Zone and now hunt by ambush. Adjusted schooling, spawn depths, predation, drops, and fishing catches.
- Added the Harpoon Crossbow with support for underwater use, five harpoon types, Quick Charge, Piercing, and Multishot.
- Newly generated vanilla shipwrecks now have an independent 30% chance of spawning a Drowned Captain.

## v1.3.4 · Predation and spawn balance

**Archived test build** · Forge.

- Standard and curious Tiger Sharks now deal 9, 12, or 15 HP of bite damage on Easy, Normal, or Hard. Existing sharks with the old default attack value migrate to the new values.
- Sailfish and Antarctic Toothfish wait 60 seconds after a successful hunt before searching for new prey.
- Mackerel now spawn in schools of 4–8. Anglerfish have a spawn weight of 1 across four deep ocean biomes and a fishing multiplier of 0.4. Sailfish weights are 5 in deep oceans and 4 in deep cold oceans.

## v1.3.3 · Combat fixes and texture updates

**Archived release** · Forge.

- Fixed a camera jump caused by position corrections when Paralysis restricted movement.
- Adjusted interactions between flintlock reloads and offhand shields. Damage interrupts now use the actual damage taken after armor.
- Fixed target selection and melee behavior for Drowned Captains, Fishermen, and Sailors. Captains can disable a shield after a successful block.
- Changed Glyde's attack interval to 96 ticks and added support for older saved health values.
- Replaced item textures and model references for raw and cooked Skipjack Tuna, raw and cooked Sailfish Fillets, and Sailfish Fins.

## v1.3.2 · Named angelfish and reload animations

**Archived release candidate** · Forge.

- Angelfish named exactly Patchy or Patchouli gain a special appearance. Names are case-insensitive. Saves and buckets preserve the special appearance and the underlying variety.
- Updated the ammunition shown in the reload animations for the flintlock pistol and blunderbuss, in either hand and in both first- and third-person views.
- Verified the model overrides for all three rifle variants across the three reload stages and the loaded state.

## v1.3.1 · Antarctic Toothfish and combat balance

**Archived release candidate** · Forge.

- Added the Antarctic Toothfish, its spawn egg, and food items. It spawns in the two frozen ocean biomes with weights of 4 and 6, fights back, and has its own loot table.
- Adjusted reload times to 60 ticks for standard flintlocks and 80 ticks for rifles. Tested interruptions, ammunition consumption, and headshot detection.
- Updated and verified shipwreck chest placement on sideways wrecks and chunk boundaries, along with the associated loot pools.

## v1.3.0 · Skipjack Tuna, Sailfish, and flintlock rifles

**Archived release** · Forge and NeoForge.

- Added Skipjack Tuna, Sailfish, related foods, and Sailfish Fins. Skipjack Tuna and Blacktip Reef Sharks can be caught in buckets. Angelfish, Groupers, Lionfish, and Cuttlefish now spawn in mangrove swamps.
- Adjusted shark swimming speeds and how Tiger Sharks choose targets to investigate.
- Added standard, scoped, and bayonet rifle variants and Slugs. Shipwreck weapon chests gained loot pools for standard rifles and Slugs.
- Brought NeoForge up to date with the ecology, hostile mobs, Paralysis, equipment, Net Fences, Creative inventory, and shipwreck changes since v1.1.0. Adapted data components, recipes, and network synchronization.

## v1.2.0 · Shipwreck crews and potions of Paralysis

**Archived release candidate** · Forge.

- Added the Drowned Fisherman, Drowned Sailor, Drowned Captain, and Glyde. Crew members have distinct combat behaviors, and each shipwreck rolls independently for a captain. Glyde throws bouncing jellyfish that cause Paralysis.
- Added Paralysis I–IV. The standard, extended, and stronger potion recipes each have drinkable, splash, lingering, and tipped-arrow forms.
- Added eight cutlasses, three flintlocks, and Grapeshot. Rebalanced damage, spread, and cooldowns for five harpoon types.
- Added waterloggable, connecting Net Fences and Cooked Tropical Fish. Reorganized the Creative inventory, food tooltips, and sound subtitles.
- Expanded angelfish varieties with the Regal Angelfish. Rebalanced Angelfish, Groupers, Mackerel, Hairtails, Cuttlefish, and Pufferfish. Cuttlefish now have 8 HP.
- Eligible shipwrecks have a 67% chance of generating one extra weapon chest, independently of the captain. Upright and sideways wrecks are supported. Later candidates refined crew territories, Paralysis synchronization, and flintlock visuals.

## v1.1.2 · Grouper spawning and swimming fixes

**Archived release candidate** · Forge.

- Groupers now spawn in connected bodies of water and patrol horizontally and vertically in open water. They spawn alone, with weights of 5, 7, and 3 in warm, lukewarm, and deep lukewarm oceans.
- Revised how Groupers approach prey while retaining short bursts of speed, ink avoidance, and escape after taking damage.

## v1.1.1 · Predator and spawn balance

**Archived release** · Forge.

- Moved Groupers into the ambient water creature category. They now hunt Cuttlefish and Mackerel and follow changes in seafloor elevation as they patrol.
- Adjusted detection range and pathfinding for Blacktip Reef Sharks, Tiger Sharks, and Barracudas. Blacktip Reef Sharks gained Mackerel as prey and a larger model and hitbox.
- Set the ambient water creature cap to 50. The default chance of an extra spawn-position attempt rose from 35% to 67% when conditions allow. Explicit settings in existing worlds still take precedence.

## v1.1.0 · Ocean spawning and fishing

**Archived release** · Forge and NeoForge.

- Rebalanced weights and group sizes for 12 species across nine ocean biomes. Mackerel now have 3 HP. Sea Urchins spawn in groups of 4–8.
- Set the default ambient water creature cap to 50, with a 35% chance of an extra spawn-position attempt under suitable conditions.
- Ordinary ocean catches now draw from a combined pool of vanilla and modded fish based on the bobber's biome. Treasure, junk, and vanilla enchantment tiers retain their existing rules.
- Cuttlefish can breed using a mix of Raw Mackerel and Tropical Fish. Saves and buckets preserve juvenile age.

## v1.0.0 · Initial release

**Archived release** · Forge and NeoForge.

- Added Angelfish, Groupers, Blacktip Reef Sharks, Mackerel, King Crabs, Sea Urchins, Cuttlefish, Hairtails, Anglerfish, Lionfish, Tiger Sharks, and Barracudas, along with swimming, escape, and hunting behaviors.
- Added Sea Platinum ore, tools, armor, and five harpoon types, with mining, processing, repair, and throwing mechanics.
- Added seafood, potions, tipped arrows, bucket capture, spawn eggs, and fishing. The revised Forge release set the default ambient water creature cap to 42 and fixed animation resource compatibility.

## v1.0.0-rc.2 · Initial release candidate

**Archived release candidate** · Forge.

- Verified the original ecosystems, items, fishing, and world saves. Corrected the relative fishing weight for Hairtail to 0.7.
- Verified loading and saving on a dedicated server. The candidate report still listed a multiplayer visual check with the final JAR as pending.

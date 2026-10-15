#!/usr/bin/env python3
"""Ad-hoc RCON probe for a modded melee attacker.

The behaviour test only drives vanilla husks and zombies, which is all the mod's own contract
needs. Answering "does this mod break <other mod>'s mob?" needs that other mob on the classpath
plus a way to make it swing at a NoAI bystander, which is what this probe does: it builds a small
arena, spawns a bystander and an attacker with the NBT you pass, arms the attacker, and then
reports the first tick the bystander lost health.

Put the mod jars in ``targets/<target>/run/mods/`` (NeoForge dev loads mods from there), start
``gradlew runServer`` in that target, and point the probe at its RCON port.

Reading the result:

* ``PROBE_FATIGUE=1`` gives the attacker Mining Fatigue 255, which turns its swing duration into
  518 ticks. A hit the mod defers therefore lands around tick 518; a hit that bypasses the mod's
  ``Mob#doHurtTarget`` hook lands immediately. That is what tells the two apart.
* ``PROBE_LIFT=<tick>:<blocks>`` lifts the bystander onto a platform mid-windup, reproducing a
  target that was displaced vertically by the attacker's own launch.

Configuration is all environment variables: ``PROBE_PORT`` (default 25646), ``PROBE_ATTACKER``,
``PROBE_ATTACKER_NBT`` (``{tag}`` is replaced with the probe tag), ``PROBE_WEAPON``,
``PROBE_VICTIM``, ``PROBE_FATIGUE``, ``PROBE_LIFT``, ``PROBE_WINDOW``.

Examples::

    # Touhou Little Maid: maid melee goes through Mob#doHurtTarget, so it is deferred.
    export PROBE_ATTACKER=touhou_little_maid:maid
    export PROBE_ATTACKER_NBT='Tags:["{tag}"],PersistenceRequired:1b,MaidTask:"touhou_little_maid:attack",MaidScheduleMode:"ALL",MaidTaskDataMaps:{"touhou_little_maid:maid_attack_list":{attack_groups:{"minecraft:villager":"hostile"}}}'
    python modded-attacker-probe.py

    # Modular Golems: the metal golem applies its own damage, so nothing is deferred.
    PROBE_VICTIM=zombie PROBE_ATTACKER=modulargolems:metal_golem \
        PROBE_ATTACKER_NBT='Tags:["{tag}"],PersistenceRequired:1b' python modded-attacker-probe.py
"""

import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import rcon  # noqa: E402  (module next to this file)

PAD_Y = 100
ENTITY_Y = 101

HOST = os.environ.get('PROBE_HOST', '127.0.0.1')
PORT = int(os.environ.get('PROBE_PORT', 25646))
PASSWORD = os.environ.get('PROBE_PASSWORD', 'behaviortest')
ATTACKER = os.environ.get('PROBE_ATTACKER', 'touhou_little_maid:maid')
ATTACKER_NBT = os.environ.get('PROBE_ATTACKER_NBT', 'Tags:["{tag}"],PersistenceRequired:1b')
WEAPON = os.environ.get('PROBE_WEAPON', 'minecraft:netherite_sword')
VICTIM = os.environ.get('PROBE_VICTIM', 'villager')
FATIGUE = os.environ.get('PROBE_FATIGUE') == '1'
LIFT = os.environ.get('PROBE_LIFT')
LIFT_TICK, LIFT_DY = ([int(value) for value in LIFT.split(':')] if LIFT else (None, None))
WINDOW_TICKS = int(os.environ.get('PROBE_WINDOW', 1000 if FATIGUE else 400))


def main():
    connection = rcon.Rcon(HOST, PORT, PASSWORD)

    def run(command, echo=True):
        response = connection.command(command)
        if echo:
            print('    %-80s -> %s' % (command[:80], response.strip()[:160]))
        return response

    run('gamerule sendCommandFeedback true')
    run('difficulty hard')
    run('kill @e[type=!player]')
    run('forceload add -2 -2 2 2')
    run('fill -2 95 -2 2 110 2 minecraft:air')
    run('fill -2 %d -2 2 %d 2 minecraft:stone' % (PAD_Y, PAD_Y))
    run('summon minecraft:%s 0.5 %d.0 0.5 '
        '{Tags:["probe_target"],NoAI:1b,PersistenceRequired:1b,Silent:1b}' % (VICTIM, ENTITY_Y))
    run('summon %s 1.5 %d.0 0.5 {%s}'
        % (ATTACKER, ENTITY_Y, ATTACKER_NBT.replace('{tag}', 'probe_attacker')))
    time.sleep(1.0)
    run('execute if entity @e[tag=probe_attacker]')
    if WEAPON != 'none':
        run('item replace entity @e[tag=probe_attacker,limit=1] weapon.mainhand with %s' % WEAPON)
    if FATIGUE:
        run('effect give @e[tag=probe_attacker,limit=1] minecraft:mining_fatigue 900 255 true')

    start = int(rcon.parse_number(run('time query gametime', echo=False)))
    first_hit = None
    lifted = False
    last_health = None
    deadline = time.time() + 300
    while time.time() < deadline:
        tick = int(rcon.parse_number(connection.command('time query gametime'))) - start
        if LIFT_TICK is not None and not lifted and tick >= LIFT_TICK:
            run('setblock 0 %d 0 minecraft:stone' % (ENTITY_Y + LIFT_DY - 1))
            run('tp @e[tag=probe_target,limit=1] 0.5 %d.0 0.5' % (ENTITY_Y + LIFT_DY))
            lifted = True
        health_response = connection.command('data get entity @e[tag=probe_target,limit=1] Health')
        if 'no entity was found' in health_response.lower():
            print('    tick %4d  target gone (last health %s)' % (tick, last_health))
            break
        health = rcon.parse_number(health_response)
        if last_health is not None and health < last_health and first_hit is None:
            first_hit = tick
            print('    tick %4d  FIRST DAMAGE  health %s -> %s' % (tick, last_health, health))
        last_health = health
        if tick > WINDOW_TICKS:
            break
        time.sleep(0.1)

    print('')
    print('    attacker %s, victim %s, fatigue %s, lift %s -> first hit %s, final health %s'
          % (ATTACKER, VICTIM, FATIGUE, LIFT or 'none', first_hit, last_health))
    connection.close()
    return 0


if __name__ == '__main__':
    sys.exit(main())

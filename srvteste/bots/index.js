// practice bots: wander around their warp, look at the nearest person and hit back
const mineflayer = require('mineflayer')
const names = ['Crystal_1', ...['Cart', 'Spear', 'Uhc', 'Pot', 'Sword'].flatMap(w => [1, 2, 3].map(n => `${w}_${n}`))]
const isBot = n => /^(crystal|cart|spear|uhc|pot|sword)_\d$/i.test(n)

function start (name) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '26.1' })
  let home, hurtAt = 0, hitAt = 0, timer
  bot.on('forcedMove', () => { if (bot.entity.position.y < 0) home = bot.entity.position.clone() })
  bot.on('entityHurt', e => { if (e === bot.entity) hurtAt = Date.now() })
  bot.once('spawn', () => {
    let tick = 0
    // mineflayer 4.39 divides the already decoded velocity by 8000, so knockback vanished
    bot._client.on('entity_velocity', p => {
      if (p.entityId === bot.entity.id) bot.entity.velocity.set(p.velocity.x, p.velocity.y, p.velocity.z)
    })
    timer = setInterval(() => {
      if (!bot.entity) return
      tick++
      const foe = bot.nearestEntity(e => e.type === 'player' && !isBot(e.username) && e.position.distanceTo(bot.entity.position) < 24)
      const fighting = foe && Date.now() - hurtAt < 10000
      bot.clearControlStates()
      if (foe) bot.lookAt(foe.position.offset(0, 1.6, 0))
      if (fighting) {
        const d = foe.position.distanceTo(bot.entity.position)
        if (d > 2.5) bot.setControlState('forward', true)
        // a full sword charge takes 625 ms
        if (d < 3 && Date.now() - hitAt >= 625) { hitAt = Date.now(); bot.attack(foe) }
      } else if (home && !name.startsWith('Crystal')) {
        if (bot.entity.position.distanceTo(home) > 6) { bot.lookAt(home.offset(0, 1.6, 0), true); bot.setControlState('forward', true) } else {
          if (tick % 20 < 6) bot.setControlState(tick % 40 < 20 ? 'left' : 'right', true)
          if (tick % 25 === 0) bot.setControlState('jump', true)
        }
      }
    }, 200)
  })
  bot.on('kicked', r => console.log(name, 'kicked', JSON.stringify(r)))
  bot.on('error', e => console.log(name, e.message))
  bot.on('end', () => { clearInterval(timer); setTimeout(() => start(name), 5000) })
}

names.forEach((n, i) => setTimeout(() => start(n), i * 700))

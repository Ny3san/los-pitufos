// joins as a person and checks warps, kit, floor repair and immortality
const mineflayer = require('mineflayer'), { Vec3 } = require('vec3')
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Tester', version: '26.1' })
const wait = ms => new Promise(r => setTimeout(r, ms))
let deaths = 0
bot.on('death', () => deaths++)
bot.on('messagestr', m => console.log('chat:', m))
bot.on('kicked', r => console.log('kicked', JSON.stringify(r)))
bot.once('spawn', async () => {
  await wait(6000)
  const inv = () => bot.inventory.slots.filter(Boolean).map(i => i.name)
  console.log('pos', bot.entity.position.toString(), 'kit', inv().slice(0, 8).join())
  console.log('players', Object.keys(bot.players).length)
  const at = bot.entity.position.floored().offset(2, -1, 0)
  console.log('floor', bot.blockAt(at).name, bot.blockAt(new Vec3(at.x, -64, at.z)).name)
  bot.chat(`/setblock ${at.x} ${at.y} ${at.z} air`); await wait(1000)
  console.log('dug', bot.blockAt(at).name)
  bot.chat('/reload'); await wait(5000)
  console.log('after reload', bot.blockAt(at).name)
  bot.chat('/damage Tester 500'); await wait(1000)
  for (let i = 0; i < 20; i++) { bot.chat('/damage Tester 6'); await wait(600) }
  console.log('health', bot.health, 'deaths', deaths)
  const c = bot.players.Crystal_1?.entity
  console.log('crystal bot', c && c.position.toString(), c && c.equipment.filter(Boolean).map(i => i.name).join())
  if (c) { for (let i = 0; i < 15; i++) { await bot.lookAt(c.position.offset(0, 1.5, 0), true); bot.attack(c); await wait(700) } console.log('after attacking, health', bot.health) }
  bot.chat('/warp sword'); await wait(4000)
  console.log('pos', bot.entity.position.toString(), 'kit', inv().join())
  process.exit(0)
})

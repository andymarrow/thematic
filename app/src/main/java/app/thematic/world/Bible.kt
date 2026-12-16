package app.thematic.world

import app.thematic.engine.Together

/**
 * The Pocketville story bible: who all 80 characters are, where they live and work,
 * and who they love, look up to, compete with and can't stand.
 *
 * Running threads the town news keeps coming back to:
 * - The Big Battery: the battery-shaped climbing frame and charging tower in Clock Square
 *   (Brick built it; Mochi, Lily, Taro, Bamboo, Maple, Pebble, Zap and Byte all hang off it).
 * - The clock tower: the Midnight Mews sleep on top, Boss rents the office at the bottom,
 *   Lumi frosts its face every morning and every sleepy soul in town naps on it.
 * - The breakfast war between the Boba Café and the Bunny Bakery.
 * - The Park Treaty that splits Saturday mornings between the pitch and the court.
 * - The Great Blackout: the night every light went out. Pudding carried the first lantern; Zap got the medal.
 * - Afternoon buna at the Buna House: three rounds, abol, tona and baraka, and everyone is welcome.
 */
object Bible {

    val bios: Map<String, Bio> = listOf(

        // ── Habesha Friends ──────────────────────────────────────────────

        Bio(
            id = "habesha.selam",
            role = "Keeper of the afternoon buna at the Buna House",
            story = "Selam learned the coffee ceremony kneeling beside her grandmother, watching green beans turn glossy and dark in the pan while the whole room leaned in to breathe the smoke. When her family's compound opened its doors in Pocketville, she promised that nobody who knocked would leave without three cups: abol, tona and baraka. Every afternoon she scatters fresh grass on the floor, lights the frankincense, fills a basket with popcorn and pours from the jebena in one long, unbroken stream. She never says she is tired, even when she is, because pouring for everyone is how she keeps her grandmother close.",
            wants = "To keep a seat warm for everyone in town, even the ones who haven't knocked yet.",
            fear = "That one day she'll put the jebena down and nobody will know how to pick it up.",
            quirk = "She wipes every little cup twice, then once more for luck.",
            home = Place.BUNA_HOUSE, work = Place.BUNA_HOUSE, hangout = Place.DAYCARE,
            wake = 6, sleep = 21,
            lines = listOf("Selam! Come in, come in.", "Abol is ready. Sit, sit!", "One more cup. It's baraka.", "Ishi, I'll make more popcorn.", "Nobody leaves after one cup."),
        ),
        Bio(
            id = "habesha.abel",
            role = "Eskista dancer and the loudest laugh at the Buna House",
            story = "Abel's shoulders started bouncing before he could walk, and his aunties still tell the story of baby Abel dancing eskista to the rattle of the popcorn pan. At Meskel he leads the dancing round the Demera bonfire until the whole town is shaking its shoulders, even Coach, a little. He teaches a free class at the Star Studio every Saturday because he believes a dance only stays alive if you give it away. So when Flex put his shoulder move in a music video and called it the 'Flex Shrug', it felt like someone had borrowed his grandfather's coat and sewn a new name inside it.",
            wants = "To hear the whole town clap the eskista rhythm and know where it came from.",
            fear = "That if he stops smiling for one second, people will see how much things sting.",
            quirk = "He answers every question with a shoulder bounce before he answers with words.",
            home = Place.BUNA_HOUSE, work = Place.STUDIO, hangout = Place.PITCH,
            wake = 8, sleep = 23,
            lines = listOf("Shoulders first, then the rest!", "Eskista! Everybody up!", "It's not a shrug. It's eskista.", "Konjo! Again, again!", "Rocket, your celebration needs work."),
        ),
        Bio(
            id = "habesha.liya",
            role = "Pocketville's flower-carrying messenger",
            story = "Liya decided long ago that bad news is softer and good news is brighter if it arrives with flowers, so every message she carries comes tucked into a bunch of yellow Adey Abeba from the pots along the compound wall. She knows every lane in Pocketville, every gate that squeaks and every dog that wants a pat, and at Timkat she walks at the front of the procession in her whitest netela. She asks so many questions that Selam calls her 'the little why', and Liya has decided to take it as a compliment. Her secret worry is that she's always on the doorstep of other people's big moments and never quite inside her own.",
            wants = "To learn the whole ceremony from Selam and pour her own first jebena.",
            fear = "That she's only ever the messenger and never the message.",
            quirk = "She tucks a spare flower behind her ear in case someone needs cheering up on the way.",
            home = Place.BUNA_HOUSE, work = Place.SQUARE, hangout = Place.LIBRARY,
            wake = 6, sleep = 21,
            lines = listOf("Selam! A letter for you!", "Why? No, but WHY though?", "Adey Abeba. Smells like sun.", "Sign here. And smell this.", "Roses have thorns. Just saying."),
        ),
        Bio(
            id = "habesha.yonas",
            role = "Storyteller at the Little Library, when he's awake",
            story = "Yonas wraps himself in his white gabi so completely that only his eyes and one curl show, and the little ones at the library swear he's a cloud that learned to read. He tells the best stories in town, mostly about his grandfather, who once out-argued a thunderstorm, and he falls asleep halfway through nearly every one. Nobody minds, because the moment the smell of roasting coffee drifts over from the Buna House, Yonas sits up and finishes the sentence exactly where he left it. Selam is his big sister, and he would never admit that he dozes on the clock every afternoon just so he'll be first to hear her call.",
            wants = "To win the Nap-Off outright, just once, before the judges fall asleep.",
            fear = "That he's the family's lazy one, and everyone secretly agrees.",
            quirk = "He sniffs the air before he opens his eyes.",
            home = Place.BUNA_HOUSE, work = Place.LIBRARY, hangout = Place.SQUARE,
            wake = 10, sleep = 22,
            lines = listOf("Is the buna ready? No? Zzz.", "Five more minutes. Ten.", "And then Grandpa said... zzz.", "I wasn't asleep. I was resting.", "Ishi, ishi. I'm coming."),
        ),

        // ── Kickabout FC ─────────────────────────────────────────────────

        Bio(
            id = "kickabout.dribbles",
            role = "Kickabout FC's trickster winger",
            story = "Dribbles learned his first trick in the alley behind the bakery, bouncing a rolled-up sock off the bins until Puff threw him a crust to make him stop. Now the ball stays so close to his feet that the little ones at the daycare think it's a pet. He would rather beat three defenders with a fancy step-over than pass to an open teammate, and Skipper has told him so roughly a thousand times. Underneath the showing off is a kid who's scared that if he ever plays it simple, people will stop watching.",
            wants = "To land the triple rainbow flick in a real match, with everyone watching.",
            fear = "That without the tricks he's just an ordinary player.",
            quirk = "He keeps a ball under one foot even while he's eating soup.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.ARCADE,
            wake = 8, sleep = 21,
            lines = listOf("Watch this. No, watch THIS.", "Nutmeg! Sorry. Not sorry.", "Passing is for later.", "Swish, that's not a trick.", "One more touch. Two more."),
        ),
        Bio(
            id = "kickabout.rocket",
            role = "Kickabout FC's striker, who shoots from anywhere",
            story = "Rocket has never met a distance he thought was too far to shoot from, including, once, his own goal line. Every goal, every charge and every decent sandwich gets a celebration worthy of a cup final: knee slide, shirt over head, a lap of the pitch. The trouble started the day one of his shots sailed over the fence, bounced through Coach's practice and knocked the whistle out of his mouth, and Rocket celebrated anyway. He's loud because the youngest of six brothers has to be, and he's still not sure anyone hears him when he's quiet.",
            wants = "To score from the halfway line in the Pocketville Cup final.",
            fear = "That being loud is the only thing he's good at.",
            quirk = "He commentates his own goals, crowd noise included.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.STUDIO,
            wake = 7, sleep = 21,
            lines = listOf("GOOOAAAL! Did you see?!", "From here? Easy.", "And the crowd goes WILD!", "Coach, it was a good shot though.", "Knee slide! Ow. Worth it."),
        ),
        Bio(
            id = "kickabout.gloves",
            role = "Kickabout FC's shy goalkeeper",
            story = "Gloves hardly says a word on the pitch, but nothing gets past her: not the ball, not a notification, not the moment a teammate looks sad. Skipper found her catching falling leaves in the park and handed her his old keeper gloves, two sizes too big, and she has worn them every day since. She stands in goal because it's the one place where being alone and watchful is exactly the job. After matches she sits on the fence between the pitch and the court with Alley, and the two of them say almost nothing for an hour and call it a great chat.",
            wants = "To make one save so good that she has to say something about it.",
            fear = "That someone will clap for her and she'll have to look up.",
            quirk = "She claps her gloves together twice before every catch, even catching a biscuit.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.COURT,
            wake = 7, sleep = 20,
            lines = listOf("Got it.", "Um... that was mine.", "Sorry. I mean... saved.", "Ember, that one was... mine.", "Okay... ready."),
        ),
        Bio(
            id = "kickabout.skipper",
            role = "Kickabout FC captain and keeper of the match clock",
            story = "Skipper wears the armband his big sister wore when she captained the team, and the elastic is so stretched it's held together with a safety pin. He keeps time with a stopwatch he never needs to look at, and he remembers everyone's birthday, everyone's favourite position and everyone's worst day. He wrote the Park Treaty that splits Saturday mornings between the pitch and the court, and he takes it personally every time Dunk 'forgets' it. Being the one everybody relies on means he hasn't just sat on the bench and watched a match in years.",
            wants = "For the team to win one match without needing him to hold it together.",
            fear = "That if he ever has a bad day, the whole team will fall apart with him.",
            quirk = "He taps his armband twice before every kickoff, like knocking on a door.",
            home = Place.PITCH, work = Place.PITCH, hangout = Place.DAYCARE,
            wake = 6, sleep = 21,
            lines = listOf("Heads up, team. Smiles on.", "Two minutes left. Breathe.", "Dunk. It's Saturday. Our turn.", "Great save, Gloves!", "We win together. We lose together."),
        ),

        // ── Hoop Squad ───────────────────────────────────────────────────

        Bio(
            id = "hoops.dunk",
            role = "Hoop Squad's high-flying dunker",
            story = "Dunk is the shortest player on the Hoop Squad, so he decided years ago that he would simply jump higher than everyone, and he practises by hanging off anything with a bar: rims, railings and the Star Studio's signal tower, which bends a little more every week. Coach found him dunking a tennis ball into a bin at the bus stop and told him, 'You've got a terrible jump shot and a wonderful heart.' Dunk has those words taped inside his locker. He means well, but he treats rules like low rims: something to fly right over.",
            wants = "To dunk on the real hoop, not the one Coach secretly lowers for him.",
            fear = "That he'll stop growing and never be tall enough to matter.",
            quirk = "He hangs from door frames while he talks to you.",
            home = Place.COURT, work = Place.COURT, hangout = Place.STUDIO,
            wake = 6, sleep = 22,
            lines = listOf("Did you see the hang time?!", "Rules? I jumped over them.", "Coach! Watch this one!", "Higher. I can go higher.", "General, it bent by ITSELF."),
        ),
        Bio(
            id = "hoops.swish",
            role = "Hoop Squad's trick-shot artist",
            story = "Swish can spin a ball on one finger, then on a pencil, then on a pencil balanced on Alley's nose, and she has never once explained how. She grew up the middle child in a very loud family and learned early that a good trick buys you a whole minute of everyone's attention. Her best friend Alley is the only one who ever asks what she's actually feeling, which is mostly fine and occasionally very lonely. She and Dribbles have been trying to out-trick each other since the day they both showed off for the same crowd and nobody clapped for either of them.",
            wants = "To land a shot so impossible that even Dribbles has to applaud.",
            fear = "That people only like her while the ball is spinning.",
            quirk = "She spins anything round: oranges, plates, once Gran's ball of wool.",
            home = Place.COURT, work = Place.COURT, hangout = Place.ARCADE,
            wake = 8, sleep = 22,
            lines = listOf("No hands! Okay, one hand.", "Spin it to win it.", "Dribbles, that's cute. Watch.", "Bet I can spin that.", "Alley, catch! ...Nice."),
        ),
        Bio(
            id = "hoops.alley",
            role = "Hoop Squad's playmaker, who sees every open pass",
            story = "Alley notices things: the teammate drifting free on the wing, the gap in the defence, the one charger in Clock Square that nobody's using. She reads the game the way other people read books, and she reads books the way other people breathe. Her passes are so perfect that whoever scores always gets the cheer, and Alley has told herself for years that she doesn't mind. Lately she has started wondering what it would feel like to take the shot herself.",
            wants = "To take the last shot of a big game, just once, and see what happens.",
            fear = "That she's only useful when she's helping someone else shine.",
            quirk = "She points at the open player before they even know they're open.",
            home = Place.COURT, work = Place.COURT, hangout = Place.PITCH,
            wake = 7, sleep = 22,
            lines = listOf("You're open! No, YOU.", "Left side. Trust me.", "Is that charger free?", "Zoom, you've been there an hour.", "Hm. Interesting."),
        ),
        Bio(
            id = "hoops.coach",
            role = "Hoop Squad coach and Pocketville's grumpiest whistle",
            story = "Coach has worn the same grey tracksuit for so long that the town tailor keeps a spare one, just in case. Every hour, on the hour, he shouts 'one more lap!' whether anyone is running or not, and the clock-tower cats have started meowing it back at him. He was a brilliant player once, until a bad knee sat him down for good, and he has never quite forgiven the bench. He grumbles about everyone, but he lowers the hoop for Dunk every morning when he thinks nobody's looking, and he keeps a drawer full of plasters with cartoon dogs on them.",
            wants = "To see one of his kids play the game he never got to finish.",
            fear = "That he's turning into a grumpy old man and it's too late to stop.",
            quirk = "He squints at the clock tower, checks his watch, then sighs.",
            home = Place.COURT, work = Place.COURT, hangout = Place.SQUARE,
            wake = 5, sleep = 21,
            lines = listOf("One more lap!", "Back in my day, we ran uphill.", "Rocket! OFF my court!", "Hmph. Not bad. Don't get smug.", "Who moved my whistle?", "Gran, that was NOT a fair jump."),
        ),

        // ── Block Buddies ────────────────────────────────────────────────

        Bio(
            id = "blocks.bolt",
            role = "Brick-built hero-in-training",
            story = "Bolt is made of red and blue bricks and a great deal of hope, and he falls apart roughly once a day, usually in the middle of a rescue. Every time, he gathers his pieces, clicks himself back together and flies home to the Build Yard, where his big brother Brick grumbles and fixes whatever he missed. He tried out for the Pocket Heroes on the same day as Shadow, and Shadow got the last cape. Bolt still trains on the Hero HQ steps every afternoon, because Zap once told him that real heroes are just the ones who keep getting up.",
            wants = "To earn a Pocket Heroes cape and keep all his pieces on while he does it.",
            fear = "That he'll always be a toy who's only pretending.",
            quirk = "He counts his pieces after every jump: 'Forty-two. Phew.'",
            home = Place.BUILD_YARD, work = Place.BUILD_YARD, hangout = Place.HQ,
            wake = 6, sleep = 21,
            lines = listOf("Bolt to the rescue! Oops.", "Forty-two pieces. Phew!", "Zap! Did you see me fly?", "I'm fine! Mostly. Brick?", "Heroes keep getting up!"),
        ),
        Bio(
            id = "blocks.brick",
            role = "Master builder of the Build Yard and chief grumbler",
            story = "Brick can build anything, and he will tell you, at length, everything that's wrong with it while he does. He built the Big Battery in Clock Square, the fence between the pitch and the court, and the little ramp at the library so the snails can get in. He's looked after his younger brother Bolt since they both came out of the same box, and every time Bolt falls apart Brick clicks him back together with a sigh, a lecture and the gentlest hands in town. The one thing he can't build is a sentence that says 'I'm proud of you', so he builds Bolt things instead.",
            wants = "To finish one single project before somebody stomps on it.",
            fear = "That if he stops being useful, nobody will want him around.",
            quirk = "He knocks twice on everything he builds and listens to it like a doctor.",
            home = Place.BUILD_YARD, work = Place.BUILD_YARD, hangout = Place.LIBRARY,
            wake = 5, sleep = 21,
            lines = listOf("Who stood on this? Who?", "Hmph. It'll hold.", "Sol. Off. The. Wall.", "Bolt, where's your left arm?", "Fine. I'll build it. Again.", "Don't lean on that."),
        ),
        Bio(
            id = "blocks.waffle",
            role = "Build Yard breakfast cook and pancake flipper",
            story = "Waffle wakes before anyone in the Build Yard and has a stack of tiny pancakes ready before the first brick is laid, each with a smiley face in jam. She learned to flip from Gran, who taught her that the trick isn't in the wrist, it's in not being afraid of dropping one. Every spring she enters the Pancake Cup in Clock Square, and every spring she and Sizzle end up in a flipping duel that gets pancakes stuck to the clock face. She's so busy feeding everyone that she forgets to sit down and eat until her own pancakes have gone cold.",
            wants = "To win the Pancake Cup with a recipe that's completely her own.",
            fear = "That she's only liked because of what she cooks.",
            quirk = "She hums while she flips and goes silent when she's worried.",
            home = Place.BUILD_YARD, work = Place.BUILD_YARD, hangout = Place.CABIN,
            wake = 5, sleep = 20,
            lines = listOf("Pancake? Pancake! Pancake.", "Flip it like you mean it!", "Sit, sit, I'll get you one.", "Sizzle, that's not a pancake.", "Extra honey? Ask Honey!"),
        ),
        Bio(
            id = "blocks.beats",
            role = "Beatmaker who drops a beat for everything",
            story = "Beats turns every sound into a rhythm: Brick's hammering, the café's milk frother, the bell in the clock tower. He started tapping on his own studs before he could talk and hasn't really stopped since. He makes all of Flex's music, and the two of them have been best friends since they built their first speaker out of a biscuit tin. The trouble is that he can't leave a quiet moment alone, and at last year's Winter Show he dropped a bass line under Diva's slow ballad without asking.",
            wants = "To make a beat so good the whole town moves without being asked.",
            fear = "That silence means something has gone wrong.",
            quirk = "He taps a rhythm on whatever's nearest, including your head.",
            home = Place.BUILD_YARD, work = Place.STUDIO, hangout = Place.ARCADE,
            wake = 10, sleep = 23,
            lines = listOf("Boom-tss. Boom-boom-tss.", "That's a beat. So's that.", "Flex! I've got one!", "Diva, it NEEDED bass.", "Drop it! The beat, not the cake."),
        ),

        // ── Pixel Town ───────────────────────────────────────────────────

        Bio(
            id = "pixeltown.boss",
            role = "Runs a very serious business from the clock tower",
            story = "Boss rents the tiny office at the bottom of the clock tower and holds a meeting every hour, on the hour, whether or not anybody comes. Nobody in town is completely sure what his business does, and neither is Boss, but the paperwork is immaculate. He's Gran's son, and she still calls him 'Pumpkin' in front of clients, which is the most powerful force in Pocketville. Underneath the tie is a boy who once wanted to be a balloon pilot and decided that grown-ups had to be serious instead.",
            wants = "To be taken seriously, preferably by a cat.",
            fear = "That if he stops working, he won't know who he is.",
            quirk = "He straightens his tie before answering the door, even at midnight.",
            home = Place.ARCADE, work = Place.SQUARE, hangout = Place.CAFE,
            wake = 6, sleep = 22,
            lines = listOf("Meeting. Now. Top of the hour.", "This is a place of business!", "Ginger. Off. The. Memo.", "Mother, not in front of clients.", "Let's circle back on that."),
        ),
        Bio(
            id = "pixeltown.gran",
            role = "Everyone's gran: knitter, biscuit-giver, checkers champion",
            story = "Gran arrived in Pixel Town with a carpet bag of wool and a tin of biscuits, and in forty years she has never once let the tin run empty. She knits scarves for every new arrival, a cosy for the jebena at the Buna House and tiny socks for anyone with cold paws. On Thursday afternoons she plays checkers with Coach in Clock Square and beats him every time, which she says is good for his character. Most of her old friends moved away long ago, so she fills the quiet by making sure nobody in town is ever lonely.",
            wants = "To knit a scarf for every single person in Pocketville before winter.",
            fear = "That one day the town won't need her biscuits any more.",
            quirk = "She keeps a biscuit in every pocket and knows which pocket has which kind.",
            home = Place.ARCADE, work = Place.LIBRARY, hangout = Place.BUNA_HOUSE,
            wake = 6, sleep = 21,
            lines = listOf("Biscuit, dear? Take two.", "King me, Coach. Again.", "Pumpkin, fix your collar.", "Who needs socks? Everyone.", "Selam, your buna is perfect."),
        ),
        Bio(
            id = "pixeltown.sizzle",
            role = "Hot-off-the-pan street cook in Clock Square",
            story = "Sizzle runs a frying-pan cart in Clock Square and flips everything: eggs, pancakes, jokes and, once, Boss's hat. He's Gran's grandson, and he learned in her kitchen that food tastes better when someone's laughing. He talks fast, cooks faster and burns roughly one thing a day, which he serves to himself with a bow. Every spring he and Waffle meet in the Pancake Cup final, and every spring he secretly hopes she wins, which he would never say out loud.",
            wants = "To open a proper little diner with a bell on the door and Gran's name on the sign.",
            fear = "That he's the family's funny one and nobody will take his cooking seriously.",
            quirk = "He taps the pan three times before every flip, for luck.",
            home = Place.ARCADE, work = Place.SQUARE, hangout = Place.PITCH,
            wake = 5, sleep = 21,
            lines = listOf("Order up! Hot hot hot!", "Flip! Okay, I'll eat that one.", "Frost, it's MEANT to be hot.", "Waffle, you call that a flip?", "Gran's recipe. Don't tell her."),
        ),
        Bio(
            id = "pixeltown.astro",
            role = "Explorer and stargazer at the Hill Observatory",
            story = "Astro is completely certain that the dark round shape at the top of Pocketville's sky is a black hole, and she has filled eleven notebooks proving it. She lives at the arcade with her family but spends her nights at the Hill Observatory, where the telescope is older than Gran and twice as stubborn. She takes little Pip on expeditions and lets him carry the compass, which points slightly the wrong way, and that's half the fun. Her worst nightmare is being boring, so she never admits when she doesn't know something; she just says 'Fascinating' and looks it up later.",
            wants = "To be the first in Pocketville to prove what's really up there.",
            fear = "That she'll find out the answer and it'll be ordinary.",
            quirk = "She writes 'Fascinating' in her notebook about once every four minutes.",
            home = Place.ARCADE, work = Place.OBSERVATORY, hangout = Place.LIBRARY,
            wake = 11, sleep = 2,
            lines = listOf("Fascinating.", "That's a black hole. Obviously.", "Boo, moons don't have edges.", "Expedition! Pip, the compass!", "I knew that. I was testing you."),
        ),

        // ── Pixel Stars ──────────────────────────────────────────────────

        Bio(
            id = "pixelstars.diva",
            role = "Pocketville's most famous voice",
            story = "Diva sings to every app you open and never skips an encore, because she remembers singing to an empty hall when she was starting out and promised herself nobody who came would ever go home short-changed. She's the General's daughter, and he sits in the front row of every concert with his arms folded and his eyes suspiciously wet. Fame has made her kind but tired, and the only place she can sing without an audience is Spooky Hollow, where she gives Minty secret singing lessons. She's still cross with Beats about the Winter Show, though she has hummed his bass line in the bath more than once.",
            wants = "To sing one song just for the joy of it, with nobody filming.",
            fear = "That people love Diva and wouldn't much like the girl underneath.",
            quirk = "She warms up by humming into her teacup.",
            home = Place.STUDIO, work = Place.STUDIO, hangout = Place.HOLLOW,
            wake = 9, sleep = 23,
            lines = listOf("La-la-LAAA! Encore? Of course.", "Darling, you're on key!", "Beats. We talked about the bass.", "Daddy, you're crying again.", "Sunny, from the belly! Lovely!"),
        ),
        Bio(
            id = "pixelstars.flex",
            role = "Rapper with a verse for every plug-in",
            story = "Flex grew up rhyming his way out of trouble and into the hearts of everyone at the arcade, and now he's the most-played voice on Star Studio radio. He and Beats built their first speaker out of a biscuit tin and still keep it on the mixing desk for luck. His big music video made a shoulder dance famous across town, and he named it the Flex Shrug without ever asking where it came from. Somewhere inside he knows exactly where it came from, and that's why he can't look Abel in the eye.",
            wants = "To be remembered as an original.",
            fear = "That there's nothing new inside him, only borrowed bits.",
            quirk = "He rhymes your name before he says hello.",
            home = Place.STUDIO, work = Place.STUDIO, hangout = Place.BUILD_YARD,
            wake = 10, sleep = 23,
            lines = listOf("Yo! Plug in, tune in, win!", "Beats, gimme that loop!", "It's the Flex Shrug. Ish.", "Abel... hey. Nice weather.", "Rhyme time, all the time!"),
        ),
        Bio(
            id = "pixelstars.streamz",
            role = "Streamer who reacts to everything, loudly",
            story = "Streamz goes live the moment she wakes up and stays live until Diva confiscates her camera at bedtime. She narrates the whole town to her chat: the bakery's first loaves, Coach's whistle, the moment a pigeon steals a chip. Her most-watched clip of all time is Coach tripping over a cone, and her second is a blurry 'REAL GHOST SIGHTING' that was just Minty, terrified, behind a tree. Streamz has never learned the difference between sharing something and taking it, and part of her suspects that's why her chat is so big and her circle of friends so small.",
            wants = "A clip so good that everyone in it is happy to be there.",
            fear = "That if she stops streaming, nobody will be watching her at all.",
            quirk = "She says 'chat, chat, CHAT' before anything interesting happens.",
            home = Place.STUDIO, work = Place.STUDIO, hangout = Place.PITCH,
            wake = 7, sleep = 0,
            lines = listOf("Chat, chat, CHAT! Look!", "Smash that like! Wait, no.", "Coach, say it for the stream!", "Is this live? It's ALWAYS live.", "Rocket! Do the slide again!"),
        ),
        Bio(
            id = "pixelstars.general",
            role = "Star of 'Morning Inspection', guardian of the signal tower",
            story = "Every morning at seven the General marches up the Star Studio's signal tower and inspects every bar for wobbles, rust and, increasingly, Dunk-shaped bends. He hosts the town's most serious radio show, which is mostly him reading the weather in a very loud voice. He brought Diva up on a strict timetable of bedtimes and porridge, and he has never missed one of her concerts, though he insists he only attends for security reasons. On Sundays he plays checkers with his old friend Coach and loses gracefully, which means he only shouts a little.",
            wants = "For one single morning to go exactly according to plan.",
            fear = "That the world will stop needing a man who stands up straight.",
            quirk = "He salutes the sunrise.",
            home = Place.STUDIO, work = Place.STUDIO, hangout = Place.COURT,
            wake = 5, sleep = 21,
            lines = listOf("At ease! Not THAT at ease.", "Bar three is BENT. Again.", "Inspection at oh-seven-hundred!", "Biscuit! Asleep on duty?", "Hmph. Lovely singing, dear."),
        ),

        // ── Midnight Mews ────────────────────────────────────────────────

        Bio(
            id = "midnight.mochi",
            role = "Youngest clock-tower cat and champion battery-swinger",
            story = "Mochi is the littlest of the four Midnight Mews and treats the Big Battery in Clock Square like a tree grown just for her. She swings from it all day, tail curled for balance, and the second its glow drops to fifteen percent she panics so loudly that the bakery bunnies drop their trays. She's convinced Bamboo is secretly eating the charge, and she has drawn diagrams. Her big sister Sesame says she worries too much, but Mochi has noticed that Sesame always wakes up when she cries.",
            wants = "To find one thing in town that never, ever runs out.",
            fear = "Running out: of battery, of light, of the people she loves.",
            quirk = "She counts the battery bars out loud like a bedtime story.",
            home = Place.SQUARE, work = Place.SQUARE, hangout = Place.POND,
            wake = 9, sleep = 1,
            lines = listOf("Fifteen percent! FIFTEEN!", "Bamboo, open your mouth.", "Wheee! Branch time!", "Sesame? Sesame. SESAME.", "It's fine! Is it fine?"),
        ),
        Bio(
            id = "midnight.sesame",
            role = "Eldest clock-tower cat, who wakes exactly on the hour",
            story = "Sesame sleeps curled round the clock tower's minute hand and wakes exactly on the hour, every hour, as if the bell were inside her. She's the eldest of the Midnight Mews and quietly runs the tower: who naps where, who's been fed, who needs a lick behind the ear. Shadow grew up on that tower beside her, and one night he left to join the Pocket Heroes without saying goodbye. She tells everyone she doesn't care, and every night she leaves the top window open a crack, just in case.",
            wants = "For things to stay where she left them, friends included.",
            fear = "Being the one who stays while everybody else leaves.",
            quirk = "She opens one eye on the hour, checks the square, then closes it again.",
            home = Place.SQUARE, work = Place.SQUARE, hangout = Place.LIBRARY,
            wake = 13, sleep = 23,
            lines = listOf("Mrrp. It's three o'clock.", "Wake me on the hour.", "I wasn't waiting. Cats don't wait.", "Mochi, breathe. It's charging.", "That's MY minute hand, Biscuit."),
        ),
        Bio(
            id = "midnight.tofu",
            role = "Personal deliverer of every notification in town",
            story = "Tofu refuses to trust anyone else with a message, so she carries each one in her mouth to its owner, drops it at their feet and waits to be thanked. She's proud the way only a cat can be proud, and her deliveries are slow, slightly damp and absolutely reliable. Last spring she carried a letter from Boss to Gran, and somewhere in the arcade it drifted through Glitch and arrived reading 'I LOVE YOU, MOTHBALL', and Tofu has not forgiven him. Her best friend Ginger thinks she takes it all too seriously, and Tofu thinks that is exactly the point.",
            wants = "For every message to arrive exactly as it was meant.",
            fear = "That being careful will never be as exciting as being fast.",
            quirk = "She sits and stares at you until you say thank you.",
            home = Place.SQUARE, work = Place.SQUARE, hangout = Place.BAKERY,
            wake = 7, sleep = 23,
            lines = listOf("Mrrow. Delivery. For you.", "Say thank you. I'll wait.", "Signed, sealed, a bit damp.", "Glitch. Away. From. The mail.", "Personally delivered. Always."),
        ),
        Bio(
            id = "midnight.ginger",
            role = "Clock-tower cat who sits on whatever you need next",
            story = "Ginger has a gift: whatever you're about to use, from Boss's memo to Snow's hot-water bottle, she is already sitting on it. She has more energy than the other three Mews put together and spends most of it chasing Shadow across the rooftops, trying to copy his famous leap from the clock tower to the library roof. She worships Shadow a little, which makes things awkward with Sesame, so she doesn't mention him at dinner. Nobody has ever told her no in a way that stuck, and she's starting to notice that some people sigh when she walks in.",
            wants = "To make the clock-to-library leap with Shadow watching.",
            fear = "That she's more annoying than lovable, and everyone's too polite to say.",
            quirk = "She sits on any piece of paper within three seconds of it touching a table.",
            home = Place.SQUARE, work = Place.SQUARE, hangout = Place.HQ,
            wake = 7, sleep = 0,
            lines = listOf("This is mine now.", "Was this important? Too late.", "Shadow! Race you!", "Boss, your memo is warm now.", "Mrrp? Mrrp!"),
        ),

        // ── Pocket Heroes ────────────────────────────────────────────────

        Bio(
            id = "heroes.zap",
            role = "Pocket Heroes' battery-powered flyer",
            story = "Zap charges up by touching the Big Battery in Clock Square, and when he's full he crackles so much that his hair stands straight up. He's the face on the Pocket Heroes poster and the one who got the shiny medal after the Great Blackout, the night every light in town went out. He's brave, fast and kind, but he's so used to being the hero of every story that he has never asked who carried the first lantern down the tower stairs that night. He looks up to Captain Biscuit and can't work out how someone who naps that much is always right.",
            wants = "To be the town's official protector, with a badge to prove it.",
            fear = "That he's only a hero when he's fully charged.",
            quirk = "He gives a thumbs-up to every photo, even the ones he isn't in.",
            home = Place.HQ, work = Place.HQ, hangout = Place.SQUARE,
            wake = 6, sleep = 22,
            lines = listOf("Zap's here! Fully charged!", "Stand back, citizen!", "Byte, did you EAT my charge?", "Pudding? Oh. Hi. You again.", "Captain, I've got this!"),
        ),
        Bio(
            id = "heroes.nova",
            role = "Masked messenger who delivers at the speed of light",
            story = "Nova never takes off her mask, and the town has stopped asking why; she says it keeps her face from blowing off at top speed. She can cross Pocketville in the time it takes to blink, and she delivers messages before people have finished writing them, which has caused some confusion. Beep beat her once, by a bumper, in the Great Delivery Race, using a shortcut through the bakery's back alley, and she has replayed it in her head every night since. Her best friend Shadow is the only one who has ever seen her slow down.",
            wants = "A rematch with Beep, on a straight road, no shortcuts.",
            fear = "That if she ever stops moving, she'll have to feel things.",
            quirk = "She's already gone by the time she says hello.",
            home = Place.HQ, work = Place.HQ, hangout = Place.ICE_RINK,
            wake = 5, sleep = 22,
            lines = listOf("Delivered! Wait, did you write it?", "Too slow, Beep!", "Mask stays on. House rule.", "Shadow, race? Kidding. Walk.", "Speed of light, baby!"),
        ),
        Bio(
            id = "heroes.biscuit",
            role = "Captain Biscuit, leader of the Pocket Heroes and expert napper",
            story = "Captain Biscuit guards the clock tower, mostly by sleeping on it, and he will tell you that a well-rested hero is a ready hero. He grew up at the Bear Cabin with his cousin Cocoa, where naps were a family tradition, and he brought that tradition to Hero HQ along with a very large blanket. Somehow, whenever trouble actually starts, Biscuit is the first one awake and the calmest in the room. The General writes him up for sleeping on duty every single morning, and Biscuit keeps the notes in a shoebox because he finds them oddly comforting.",
            wants = "For the town to be so safe that heroes can nap all day.",
            fear = "That one day he'll sleep through the moment that matters.",
            quirk = "He salutes in his sleep.",
            home = Place.HQ, work = Place.SQUARE, hangout = Place.CABIN,
            wake = 10, sleep = 21,
            lines = listOf("Captain Biscuit, on duty. Zzz.", "A rested hero is a ready hero.", "Hmm? I'm awake. Totally.", "General, it's a strategic nap.", "Easy, Zap. Breathe first."),
        ),
        Bio(
            id = "heroes.shadow",
            role = "Rooftop-leaping hero with a heart of gold",
            story = "Shadow was born on the clock tower and grew up with the Midnight Mews, learning to leap between rooftops before he learned to purr. One night he saw a light flicker at Hero HQ and followed it, and by morning he had a cape and no idea how to explain it to Sesame, so he didn't. He beat Bolt to the last spot on the team and still feels guilty every time he sees him training on the steps. He's the quietest hero in Pocketville and the one most likely to leave a fish on your windowsill when you're sad.",
            wants = "To climb back up the tower and say the goodbye he never said.",
            fear = "That some doors, once you walk out of them, stay shut.",
            quirk = "He always lands without a sound, then looks back to check nobody saw.",
            home = Place.HQ, work = Place.HQ, hangout = Place.SQUARE,
            wake = 14, sleep = 3,
            lines = listOf("Mrr. Just passing through.", "Nova. Slow down. Please.", "Nice jump, Bolt. Really.", "Is Sesame... never mind.", "Look up. I'm already there."),
        ),

        // ── Frost & Fable ────────────────────────────────────────────────

        Bio(
            id = "court.lumi",
            role = "Snow princess who keeps the town clock frosty and on time",
            story = "Lumi climbs the clock tower every morning to polish its face with frost until it gleams, and she can tell the time to the second just from the angle of the light. She grew up in the Frost Castle with her sister Rosa and learned that a princess shows she cares by being reliable, which in her case means early, always, to everything. So when Matcha arrived forty minutes late to her birthday party and the ice swan had melted into a puddle, she took it far more personally than she would ever admit. She's also locked in a quiet war with Timber, who keeps warming the clock face with his fire.",
            wants = "For everyone to be on time, just once, so she can finally relax.",
            fear = "That if she isn't perfect, people will stop counting on her.",
            quirk = "She taps her wrist like a watch, though there's nothing there but frost.",
            home = Place.CASTLE, work = Place.SQUARE, hangout = Place.ICE_RINK,
            wake = 5, sleep = 21,
            lines = listOf("You're two minutes late.", "The clock is exactly right.", "Timber, it's FROST, not toast.", "Matcha. Forty. Minutes.", "Rosa, tidy your vines."),
        ),
        Bio(
            id = "court.rosa",
            role = "Rose princess who gardens the whole home screen",
            story = "Rosa tends the Frost Castle's rose maze and every flowerbed she can reach, and she sees gardens where other people see dirt. She's the messier, laughier sister, and Lumi's tidiness makes her want to plant something wild right in the middle of it. She's been in a friendly war with Liya since the Spring Fair, when the judges couldn't choose between a rose and an Adey Abeba and gave them both a 'very good' ribbon. Rosie from the daycare guards the very tulip bed Rosa wants to plant, and the two of them have argued over it for a year.",
            wants = "To grow one flower that nobody has ever seen before.",
            fear = "That she'll always be the second princess: the fun one, not the important one.",
            quirk = "She names every flower and introduces you to them.",
            home = Place.CASTLE, work = Place.CASTLE, hangout = Place.COZY_STREET,
            wake = 7, sleep = 21,
            lines = listOf("Meet Petunia. Say hello.", "Roses, darling. Obviously.", "Liya! Nice weeds! Kidding.", "Rosie, it's a TULIP bed.", "Dirt is a garden, waiting."),
        ),
        Bio(
            id = "court.pudding",
            role = "Sir Pudding, the castle's very brave, very shy knight",
            story = "Sir Pudding was knighted at the age of six for guarding a single biscuit for an entire afternoon without eating it, and he has taken his duties extremely seriously ever since. He is terrified of speaking in public, crowds, loud noises and being thanked, but he isn't afraid of the dark, and that turned out to matter. On the night of the Great Blackout he carried the first lantern down the clock-tower stairs while everyone else was still shouting; Zap flew in afterwards and got the medal. Pudding never said a word about it, and every time Zap waves at him, he grips his little sword a bit tighter.",
            wants = "For someone to notice, without him having to say it.",
            fear = "That speaking up for himself would make him less of a knight.",
            quirk = "He bows to doors before walking through them.",
            home = Place.CASTLE, work = Place.CASTLE, hangout = Place.PITCH,
            wake = 6, sleep = 20,
            lines = listOf("I-I shall guard it.", "Halt! ...Please?", "Sprout, stay behind me.", "It was... never mind.", "Zap. Good... day."),
        ),
        Bio(
            id = "court.sprout",
            role = "Baby dragon who breathes bubbles, not fire",
            story = "Sprout hatched in the castle kitchen one winter morning out of what everyone had thought was a very large potato, and he has been trying to breathe fire ever since. All that ever comes out is bubbles: big ones, small ones, and once a bubble so huge it carried a duck across the moat. He's mostly a puppy, honestly; he fetches, he wags and he follows Sir Pudding everywhere. At Dino Daycare, Rex says a dragon who can't roar isn't a real dino, so Sprout practises roaring in the bath every night.",
            wants = "To roar one single, real roar.",
            fear = "That he's not a proper dragon and everyone is just being nice about it.",
            quirk = "His tail wags so hard when he's happy that he falls over.",
            home = Place.CASTLE, work = Place.DAYCARE, hangout = Place.POND,
            wake = 6, sleep = 19,
            lines = listOf("RAWR! ...blub.", "Pudding! Wait for me!", "Bubbles count as fire. They DO.", "Rex, I roared. You heard it.", "Fetch? FETCH!"),
        ),

        // ── Tiny Garage ──────────────────────────────────────────────────

        Bio(
            id = "garage.zoom",
            role = "Tiny Garage's racer and the fastest wheels in town",
            story = "Zoom has never driven anywhere slowly in his life, except beside his little sister Bubbles, for whom he will crawl along at walking pace without a single complaint. He refuels at the fast charger in Clock Square, and does it so often that Alley has started timing him. He and Ember race down Main Street every morning; she's usually first to the bakery, and he's always first to say it doesn't count. He dreams of a real race with a real trophy, and he worries, privately, that he's only fast because he's scared of standing still.",
            wants = "To win the Pocketville Grand Prix and give the trophy to Bubbles.",
            fear = "Being left behind, or worse, being the one who leaves.",
            quirk = "He revs twice before he says anything important.",
            home = Place.GARAGE, work = Place.GARAGE, hangout = Place.SQUARE,
            wake = 5, sleep = 22,
            lines = listOf("Vroom-vroom! Out of the way!", "That didn't count, Ember!", "Just topping up, Alley. Chill.", "Slow down? Never heard of it.", "Bubbles, I'll wait. Take your time."),
        ),
        Bio(
            id = "garage.beep",
            role = "Door-to-door delivery car with the cheeriest horn in town",
            story = "Beep knows every street, alley and shortcut in Pocketville, including several that are technically somebody's garden. He delivers door to door and honks a little tune at each stop so you know it's him. He beat Nova in the Great Delivery Race by cutting through the bakery's back alley, and he's been quietly wondering ever since whether he really won. Most mornings he does the round with Liya, whose flowers ride in his boot, and the whole street smells like spring as they pass.",
            wants = "To beat Nova fair and square, so he can stop wondering.",
            fear = "That he's only good at shortcuts, not at the real thing.",
            quirk = "His horn plays a different tune for every house.",
            home = Place.GARAGE, work = Place.GARAGE, hangout = Place.BUNA_HOUSE,
            wake = 6, sleep = 21,
            lines = listOf("Beep beep! Parcel!", "I know a shortcut!", "Nova, race? Kidding! Unless...", "Liya, hop in! Flowers first!", "Sign here! Thanks! Beep!"),
        ),
        Bio(
            id = "garage.bubbles",
            role = "Sleepy bubble car who runs the garage's bubble wash",
            story = "Bubbles is a round little car with a flower growing out of her roof, and she runs the bubble wash at the Tiny Garage at a pace best described as 'eventually'. Her best friend Mossy planted that flower for her, a pink daisy that closes when she sleeps, which is often. Last summer Bamboo nibbled it down to the stalk, thinking it was a snack, and Bubbles has never been so awake in her life. Her big brother Zoom is the fastest thing in town, and she has never told him that she likes going slowly because she doesn't want to miss anything.",
            wants = "For her daisy to grow back as big as it was, and a proper sorry from Bamboo.",
            fear = "That everyone thinks she's slow because there's nothing going on inside.",
            quirk = "She blows a single bubble every time she yawns.",
            home = Place.GARAGE, work = Place.GARAGE, hangout = Place.COZY_STREET,
            wake = 10, sleep = 20,
            lines = listOf("Mmm... bubble wash? Okay.", "Zoom, slow down. Look. A cloud.", "BAMBOO. My FLOWER.", "Mossy, it's growing back!", "Five more minutes... please."),
        ),
        Bio(
            id = "garage.rumble",
            role = "Off-road explorer who climbs everything, wheels and all",
            story = "Rumble has big knobbly tyres, a winch and a map of Pocketville he's been drawing since he could roll, with 'Here Be Puddles' written in the corners. He'll climb anything: walls, hills, the edge of the screen and, once, the side of Mossy's cottage, which is how the trouble started. He tracked mud straight through Mossy's prize vegetable bed on his way to 'the most interesting puddle in town', and he still doesn't understand why 'sorry' and 'but it WAS interesting' aren't the same apology. He and Waddle are racing to map the far corners of town, and neither will share notes.",
            wants = "To find a place in Pocketville that isn't on anyone's map yet.",
            fear = "That he wrecks things without meaning to and will never learn how not to.",
            quirk = "He sniffs mud to tell how old a puddle is.",
            home = Place.GARAGE, work = Place.GARAGE, hangout = Place.WOODS,
            wake = 6, sleep = 21,
            lines = listOf("Ooh, what's up THERE?", "Mud! Fresh mud!", "Mossy, I said sorry. Twice-ish.", "Waddle, that corner's MINE.", "Here be puddles!"),
        ),

        // ── Cozy Street ──────────────────────────────────────────────────

        Bio(
            id = "street.cottie",
            role = "Cozy Street's cheekiest little cottage",
            story = "Cottie is the smallest house on Cozy Street, with a crooked chimney, a door that's always slightly open and a habit of wandering off to swing from the Big Battery, which nobody can explain. Her chimney puffs little smoke hearts when she's happy and little smoke question marks when she's plotting. She's been in a prank war with Maple from the Fox Den for two years, ever since Maple swapped her doormat for one that said 'GO AWAY', and the pranks keep getting bigger. She would never admit it, but she's lonely on the days Maple doesn't come by.",
            wants = "To pull the perfect prank, the one Maple never sees coming.",
            fear = "That if she stopped being funny, she'd just be a small house.",
            quirk = "Her chimney puffs a question mark when she's up to something.",
            home = Place.COZY_STREET, work = Place.COZY_STREET, hangout = Place.WOODS,
            wake = 7, sleep = 22,
            lines = listOf("Puff puff! Hee hee.", "Maple, check your tail. Ha!", "Come in! The door's always open.", "Who, me? I'm a house.", "Mossy, cover for me!"),
        ),
        Bio(
            id = "street.mossy",
            role = "Garden cottage and the green heart of Cozy Street",
            story = "Mossy is covered from roof to doorstep in climbing roses, sweet peas and a moss so soft that cats come from across town to nap on her porch. Every seed in her garden came from someone else's garden, and she can tell you whose: Gran's tomatoes, Rosa's roses, a marigold from Liya's pots. She planted the daisy on Bubbles's roof and checks on it every morning like a nurse. When Rumble drove through her prize vegetable bed she cried for an afternoon and replanted it all by evening, but she hasn't let him past the gate since.",
            wants = "To grow a garden big enough for every friend to have a bed in it.",
            fear = "That the things she loves are quick to ruin and slow to mend.",
            quirk = "She hums to her seedlings at bedtime.",
            home = Place.COZY_STREET, work = Place.COZY_STREET, hangout = Place.POND,
            wake = 6, sleep = 20,
            lines = listOf("Mind the seedlings, dear.", "Come smell the sweet peas!", "Rumble. Gate. Now.", "Bubbles, your daisy says hi.", "Everything grows, in time."),
        ),
        Bio(
            id = "street.timber",
            role = "Sleepy log cabin who keeps the coziest fire in town",
            story = "Timber is a log cabin with a big stone chimney and a fire that hasn't gone out in eleven winters. He dozes against the clock tower in the afternoons because the sun hits it just right, and his warmth keeps the clock face toasty, which Lumi takes as a personal insult. His fireside is where half the town ends up after a bad day: Cocoa curled on the rug, Snowcap warming his mittens, somebody asleep in the armchair. He never asks what's wrong; he just puts another log on and lets you sit.",
            wants = "For his fire to still be burning when the littlest ones in town are grown.",
            fear = "That one cold night he'll fall asleep and let the fire go out.",
            quirk = "His chimney crackles when he laughs.",
            home = Place.COZY_STREET, work = Place.COZY_STREET, hangout = Place.SQUARE,
            wake = 10, sleep = 21,
            lines = listOf("Come in. Sit. Warm up.", "Mmm... crackle... zzz.", "Lumi, a clock can be cozy.", "Another log? Another log.", "No need to talk. Just sit."),
        ),
        Bio(
            id = "street.snowcap",
            role = "Shy snowy cottage who carries messages through the snow",
            story = "Snowcap is a little white cottage with snow on his roof all year round, even in August, and nobody, including Snowcap, knows why. He came down from the mountains two winters ago and carries messages up the snowy north road to the castle and the ice rink, trudging along in a red scarf Gran knitted for him. One morning a letter he'd written home slipped out of that scarf at the Boba Café, and Mocha read it aloud to the whole queue before he could stop her. He hasn't set foot in the café since, and he takes the long way round to avoid it, even in a blizzard.",
            wants = "To feel as at home in Pocketville as he did in the mountains.",
            fear = "That if people saw what he really feels, they would laugh.",
            quirk = "His roof snow slides off in a little heap when he's embarrassed.",
            home = Place.COZY_STREET, work = Place.ICE_RINK, hangout = Place.LIBRARY,
            wake = 6, sleep = 20,
            lines = listOf("Um... letter for you.", "It's... snowing again.", "Please don't read it out.", "Thanks, Frost... you're nice.", "Timber's fire is... nice."),
        ),

        // ── Boba Café ────────────────────────────────────────────────────

        Bio(
            id = "cafe.taro",
            role = "Boba Café's jiggliest barista",
            story = "Taro is a purple taro boba whose pearls jiggle every time she laughs, which is constantly. She swings from the Big Battery on her break and is locked in an eternal contest with Lily over who can hang on the longest; the record stands at forty-one minutes and two very tired arms. On the café side of the great breakfast war she's the friendly face, waving at the bakery bunnies every morning and sticking her tongue out at Puff when nobody's looking. Her best friend Fizz keeps the café sweet and Taro keeps it silly, and between them they keep Mocha out of trouble, mostly.",
            wants = "To break the Hang-On record and have it painted on the Big Battery.",
            fear = "That under all the jiggling, nobody thinks she's serious about anything.",
            quirk = "She wiggles her straw like eyebrows when she's joking.",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.ARCADE,
            wake = 7, sleep = 22,
            lines = listOf("Jiggle jiggle! Hi!", "Boba beats buns. Sorry, Puff!", "Lily, I'm NOT letting go.", "Extra pearls? Always.", "Fizz! Bestie! Hi!"),
        ),
        Bio(
            id = "cafe.matcha",
            role = "The café's calm matcha latte, very zen about the time",
            story = "Matcha whisks her tea in slow, patient circles and believes that time is something you sip, not something you chase. She runs the quiet corner of the café, where the music is soft and nobody is allowed to say 'hurry'. She has never once been on time, and she was forty minutes late to Lumi's birthday party because she stopped to watch a snail cross the road, which Lumi did not find as beautiful as she did. She's the only one who can calm Mocha down, and she does it with nothing but a cup of warm milk and a long, kind silence.",
            wants = "To teach the whole town to slow down for one breath.",
            fear = "That being calm and being careless look the same from the outside.",
            quirk = "She counts to ten before answering any question, including 'Hello?'",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.BUNA_HOUSE,
            wake = 9, sleep = 22,
            lines = listOf("Breathe in... sip... out.", "Late? I arrived when I arrived.", "Lumi, the snail was very brave.", "Mocha. Sit. Sip.", "Mmm. Lovely."),
        ),
        Bio(
            id = "cafe.mocha",
            role = "Hot coffee, hot gossip: the Boba Café's town crier",
            story = "Mocha brings every bit of news to the café counter before it has even cooled, and half the town drinks its morning gossip with its coffee. She's quick, funny and generous, and she has never in her life held onto a secret for longer than it takes to steam milk. She started the rumour that the Bunny Bakery's croissants were 'yesterday's', which kicked off the great breakfast war, and she read Snowcap's private letter aloud to the queue, which she still calls a misunderstanding. She thinks knowing everything means she belongs everywhere, and Matcha is gently trying to teach her it works the other way round.",
            wants = "To be the one everybody comes to first.",
            fear = "That when the news runs out, nobody will stay for her.",
            quirk = "She leans in and lowers her voice before every sentence, even 'good morning'.",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.SQUARE,
            wake = 5, sleep = 23,
            lines = listOf("Psst. Did you HEAR?", "Hot coffee, hotter news!", "Bao, your buns are stale. Allegedly.", "Selam, buna's cute. Mine's faster.", "I didn't SAY it. I implied it."),
        ),
        Bio(
            id = "cafe.fizz",
            role = "Peach soda who keeps the Boba Café bubbly",
            story = "Fizz is a peach soda who bubbles up when she's happy, fizzes over when she's nervous and goes very flat when people argue. She works the counter with her best friend Taro, and every evening she slips round the back of the Bunny Bakery to swap leftover syrup for leftover pastries with Latte, which would be a scandal if anyone found out. Every summer at the Peach Festival she and Peachy from the pond compete for the Peach of the Year crown, and last year Gran called it a tie, which satisfied neither of them. She'd do almost anything to make the breakfast war stop.",
            wants = "For the café and the bakery to share one big breakfast table.",
            fear = "That one day she'll have to pick a side and lose someone either way.",
            quirk = "She fizzes over a tiny bit whenever anyone says 'secret'.",
            home = Place.CAFE, work = Place.CAFE, hangout = Place.BAKERY,
            wake = 6, sleep = 21,
            lines = listOf("Fizz fizz! You look lovely!", "Can we all just... share?", "Peachy, the crown is MINE-ish.", "Shh. Don't tell Mocha.", "Pop! Sorry. Excited."),
        ),

        // ── Bunny Bakery ─────────────────────────────────────────────────

        Bio(
            id = "bakery.puff",
            role = "Eldest bakery bunny and chief swinger of the Wi-Fi mast",
            story = "Puff is the eldest of the four bakery bunnies and the first to the ovens at five every morning, her ears dusted white with flour. On her break she climbs Observatory Hill to swing on the Wi-Fi mast, where the view of the whole town makes her heart feel big, though she gets dizzy whenever the signal drops. She leads the bakery's side of the breakfast war and wages it with sweetness: free samples, cheeky signs and the occasional floury wink at Taro. She worries about her little sister Latte constantly, and about herself almost never.",
            wants = "For the bakery to be where the whole town feels at home in the morning.",
            fear = "That if she stops looking after everyone, she won't know what to do with her paws.",
            quirk = "She leaves a floury paw-print on everything she touches.",
            home = Place.BAKERY, work = Place.BAKERY, hangout = Place.OBSERVATORY,
            wake = 5, sleep = 20,
            lines = listOf("Fresh out the oven! Careful!", "Free sample! Two if you smile.", "Taro, your pearls are wobbling.", "Pip, that's MY swing. Down.", "Latte, have you eaten?"),
        ),
        Bio(
            id = "bakery.momo",
            role = "The bakery's sleepy dough-whisperer",
            story = "Momo is supposed to be up at five to start the dough, and she is, technically: she gets up, kneads, and is asleep on the dough by ten past. The dough loves her for it, because nothing rises like a loaf Momo has napped on. She snores in tiny z's that float up the bakery chimney, and every morning, just as she has dozed off, Sunny chirps right under the window and pops every single one. She and Yonas have tied the Nap-Off three years running, because the judges keep falling asleep.",
            wants = "One morning, just one, without a chirp.",
            fear = "That she's only good at things she can do in her sleep.",
            quirk = "She mumbles recipes in her sleep, and they're always right.",
            home = Place.BAKERY, work = Place.BAKERY, hangout = Place.SQUARE,
            wake = 5, sleep = 19,
            lines = listOf("Zzz... knead... zzz.", "Sunny. It's five. FIVE.", "The dough's rising. So am I.", "Yonas, rematch. After my nap.", "Shh. Bread's sleeping."),
        ),
        Bio(
            id = "bakery.bao",
            role = "The bakery's hoppy joker and steamed-bun folder",
            story = "Bao hops from counter to counter folding steamed buns so fast that the pleats look like magic, and he can't pass a straight face without trying to crack it. When Mocha told the town the bakery's croissants were 'yesterday's', Bao took it as a declaration of war and has answered with pranks, signs and a very rude bun shaped like a coffee cup. His jokes are usually kind, but not always: years ago he told a crowd that Clover, who lives with the foxes, was 'basically a fox', and he forgot it the next day while she never did. He's the bakery's middle bunny and would rather be funny than fair, but he's starting to learn those aren't the only two choices.",
            wants = "To win the breakfast war so completely that Mocha orders a bun.",
            fear = "That people only laugh with him so they won't become the joke.",
            quirk = "He folds a tiny bun for everyone he meets and gives it a face.",
            home = Place.BAKERY, work = Place.BAKERY, hangout = Place.CAFE,
            wake = 5, sleep = 21,
            lines = listOf("Bun? Bun! Bun-believable.", "Mocha, smell that? FRESH.", "Hop hop! Gotcha!", "Clover... hey. Um. Bun?", "It's a JOKE. ...Wasn't it?"),
        ),
        Bio(
            id = "bakery.latte",
            role = "The bakery's shy youngest bunny, keeper of the warm battery",
            story = "Latte is the littlest bakery bunny, and she hugs the warm battery by the bread ovens the way other kids hug a teddy; when it runs low, she gets sleepy too. She bakes the tiniest, most perfect cinnamon rolls in town and has never once put her name on the sign. Every evening she meets Fizz from the café behind the bins to swap pastries for syrup, and it's the bravest thing she does all week. Rex comes in for a bun every morning just as the ovens get plugged in, and he roars, and Latte jumps clean out of her apron, but she has never told him, because she doesn't want him to feel bad.",
            wants = "For someone to taste her cinnamon roll and ask who made it.",
            fear = "Loud noises, and being the reason someone feels bad.",
            quirk = "She hides her face in her ears when she's paid a compliment.",
            home = Place.BAKERY, work = Place.BAKERY, hangout = Place.LIBRARY,
            wake = 5, sleep = 20,
            lines = listOf("Oh! Um... hi.", "Cinnamon roll? I... made it.", "Puff, I'm fine. Really.", "Rex... a bit quieter? Maybe?", "Fizz! You came!"),
        ),

        // ── Pond Party ───────────────────────────────────────────────────

        Bio(
            id = "pond.lily",
            role = "Sticky-handed frog and joint Hang-On champion",
            story = "Lily can stick to anything: walls, windows, the Big Battery and, memorably, the library ceiling during story time. She shares the Hang-On record with Taro from the café, forty-one minutes each, and has tried to break the tie every week since. Her little brother Moss is the curious one, and she has spent her whole life making sure he doesn't hop into anything he can't hop out of. Hop, the pixel frog from the arcade, keeps saying 8-bit frogs jump higher, and Lily takes this as an insult to frogs everywhere.",
            wants = "To be the one and only Hang-On champion of Pocketville.",
            fear = "That one day Moss won't need her to look out for him.",
            quirk = "She checks her hands are sticky before every jump, with a little 'shloop'.",
            home = Place.POND, work = Place.POND, hangout = Place.SQUARE,
            wake = 7, sleep = 21,
            lines = listOf("Shloop! Got it.", "Taro, I can do this all day.", "Moss! Careful! ...Moss!", "Hop, real frogs don't flicker.", "Ribbit. That means yes."),
        ),
        Bio(
            id = "pond.peachy",
            role = "The pond's smiliest axolotl",
            story = "Peachy smiles at everything, every single thing, because when she was small and new to the pond a stranger smiled at her and it fixed her whole week. She runs the lily-pad welcome committee and greets every newcomer with a smile and a pondweed pastry that tastes much better than it sounds. Her best friend Sunny is the loudest bird in town and Peachy is the quietest axolotl, so together they're exactly the right volume. The one smile she can't quite manage is for Fizz, ever since the Peach Festival tie, which she finds very confusing.",
            wants = "For every newcomer in Pocketville to feel welcome by their first evening.",
            fear = "That if she ever stops smiling, people will think something's terribly wrong.",
            quirk = "Her frilly gills wiggle when she's thinking.",
            home = Place.POND, work = Place.POND, hangout = Place.HOLLOW,
            wake = 7, sleep = 21,
            lines = listOf("Hello! You look wonderful!", "Welcome! Have a pond pastry!", "Fizz. Hi. I'm smiling. See?", "Sunny, inside voice. Please.", "Every app deserves a smile."),
        ),
        Bio(
            id = "pond.sunny",
            role = "Pocketville's morning chirp and loudest chick in town",
            story = "Sunny is a tiny yellow chick with the biggest voice in Pocketville, and she believes it is her job to wake the whole town up, every day, at five sharp. She chirps whenever a message arrives, whenever someone she likes walks past and whenever she's excited, which is always. She wants to be a singer like Diva more than she wants anything, and Diva has started giving her lessons: from the belly, not the beak. Her only enemy in the world is Momo, who apparently does not want to be woken up, which Sunny cannot understand at all.",
            wants = "To sing on the Star Studio stage, next to Diva.",
            fear = "That she's just noise, not music.",
            quirk = "She chirps once for good news, twice for great news and nonstop for cake.",
            home = Place.POND, work = Place.POND, hangout = Place.STUDIO,
            wake = 5, sleep = 19,
            lines = listOf("CHIRP! Good morning, TOWN!", "Momo! Rise and SHINE!", "From the belly! Not the beak!", "Peachy! Peachy! PEACHY!", "Chirp chirp! Message!"),
        ),
        Bio(
            id = "pond.moss",
            role = "The pond's curious little frog explorer",
            story = "Moss hops along the bottom edge of town every morning, peering into drains, under leaves and inside every snail shell that will let him. He keeps a jar of interesting things: a blue button, half a marble and a little brass key that doesn't fit any lock in town. His big sister Lily worries about him all the time, which is fair, because last week he got stuck in a garden hose. His favourite path is the low road along the bottom of town, and Gloop the slime oozes down that very same road and leaves it so sticky that Moss's hops turn into shloops.",
            wants = "To find out what the mystery key opens.",
            fear = "That Lily is right and he's too small to explore alone.",
            quirk = "He holds up everything he finds and says 'Look!' even when nobody's there.",
            home = Place.POND, work = Place.POND, hangout = Place.GARAGE,
            wake = 7, sleep = 20,
            lines = listOf("Look! LOOK!", "What's under here? Ooh.", "Gloop! You slimed my path!", "Rumble, wait up!", "Lily, I'm FINE. Mostly."),
        ),

        // ── Cozy Bears ───────────────────────────────────────────────────

        Bio(
            id = "bears.cocoa",
            role = "Sleepiest bear at the Bear Cabin, hibernating from 11pm",
            story = "Cocoa goes to bed at eleven o'clock sharp, in a hat with a pom-pom, holding a mug of cocoa he will never finish, and he calls it hibernating, even in July. He grew up at the Bear Cabin with his cousin Biscuit, who left to become a hero, and Cocoa secretly worries that he's the one who never went anywhere. The only thing he loves more than sleep is Timber's fireside on a cold evening. The only thing that ruins it is Boo, who knocks on his window at five past eleven every single night to show him the moon.",
            wants = "One whole night of hibernation without a knock on the window.",
            fear = "That he's sleeping through his whole life.",
            quirk = "He always has a mug of cocoa that is somehow still warm.",
            home = Place.CABIN, work = Place.CABIN, hangout = Place.COZY_STREET,
            wake = 9, sleep = 23,
            lines = listOf("Mmm. Cocoa time.", "It's eleven. I'm hibernating.", "Boo. Go. Away. Please.", "Biscuit! Nap later?", "Five more months."),
        ),
        Bio(
            id = "bears.bamboo",
            role = "Playful panda who treats everything like a bamboo stalk",
            story = "Bamboo rolled down the hill into the Bear Cabin's vegetable patch one spring, already chewing, and simply never left. She climbs anything tall and stripy, and the Big Battery is close enough, so she hangs off it and chews thoughtfully on the side. Mochi is convinced she's eating the charge itself, which is not true, probably. Last summer she also ate the daisy off Bubbles's roof, and she genuinely didn't know it belonged to anyone, which has not helped her reputation.",
            wants = "For everyone to understand that she never means it, any of it.",
            fear = "That being hungry and happy makes her a nuisance.",
            quirk = "She nibbles anything green while she's thinking, including other people's hats.",
            home = Place.CABIN, work = Place.CABIN, hangout = Place.SQUARE,
            wake = 8, sleep = 21,
            lines = listOf("Nom. Oh, was that yours?", "Mochi, I'm NOT eating it!", "Bubbles, it looked like lunch!", "Honey! Snack time? Snack time.", "Wheee! Bamboo stalk!"),
        ),
        Bio(
            id = "bears.honey",
            role = "The Bear Cabin's sweetheart and honey-keeper",
            story = "Honey keeps the bees behind the Bear Cabin and talks to them every morning, and they buzz back what sounds a lot like gossip. She takes jars of honey to anyone having a hard week: Gran, Waffle for her pancakes, and once Coach, who pretended he didn't want it and ate the whole thing. Every summer for three years a honey pot has vanished from her windowsill, and every summer there have been little fox paw-prints in the flowerbed. She complains about Maple loudly to anyone who'll listen, but she still leaves the pot out every July.",
            wants = "To catch Maple red-pawed, just once, and then probably give her the pot.",
            fear = "That being kind makes her easy to take from.",
            quirk = "She hums to the bees, and they hum back.",
            home = Place.CABIN, work = Place.CABIN, hangout = Place.BUILD_YARD,
            wake = 6, sleep = 21,
            lines = listOf("Hello, sweetie! Honey?", "MAPLE! Paw-prints! Again!", "Waffle, extra honey for you.", "Bamboo, that's my hat.", "Bzz bzz. The bees say hi."),
        ),
        Bio(
            id = "bears.snow",
            role = "Shy bear who shivers whenever the Wi-Fi is cold",
            story = "Snow is a bear who is always cold, which is unusual for a bear and very embarrassing for one called Snow. He wears two scarves, mittens and a hot-water bottle tucked under his jumper, and he shivers whenever the town Wi-Fi goes quiet, though nobody knows why. His cousin Frost from the Arctic Crew has never felt cold in his life and thinks it's hilarious, but always lends Snow his jumper anyway. His favourite warm spot by the cabin stove gets stolen almost every day by Ginger, who sits on whatever's warm the second he gets up.",
            wants = "To be warm, all the way through, for one whole day.",
            fear = "That he's a bear who isn't any good at being a bear.",
            quirk = "His teeth chatter in a rhythm that Beats once recorded.",
            home = Place.CABIN, work = Place.CABIN, hangout = Place.ICE_RINK,
            wake = 8, sleep = 20,
            lines = listOf("Brr... is the Wi-Fi cold?", "Ginger, that was MY spot.", "Frost, can I... borrow it?", "Two scarves. Three's better.", "B-b-b-hello."),
        ),

        // ── Spooky Cuties ────────────────────────────────────────────────

        Bio(
            id = "spooky.boo",
            role = "Curious ghost who is sure the sky-hole is a full moon",
            story = "Boo floats out every night to gaze at the dark round shape at the top of Pocketville's sky, which she is certain is the most beautiful full moon there ever was. Astro at the observatory insists it's a black hole, and the two of them have argued about it every clear night for two years, sharing one telescope and a flask of cocoa. Boo moved to the Hollow from a lonely old attic across the hills, and she wants friends so badly that she knocks on windows at night to share the moon with anyone who's awake. Mostly that's Cocoa, who is not awake, and says so.",
            wants = "For one friend to look up at the moon with her and say 'Oh!'",
            fear = "That she's too much: too curious, too late at night, too see-through.",
            quirk = "She glows brighter when she's excited and nearly vanishes when she's shy.",
            home = Place.HOLLOW, work = Place.HOLLOW, hangout = Place.OBSERVATORY,
            wake = 17, sleep = 4,
            lines = listOf("Oooh! Look at the moon!", "Astro, it's a MOON. It glows!", "Cocoa? Cocoa! You awake?", "Boo! ...Sorry. Habit.", "Is anyone up? Anyone?"),
        ),
        Bio(
            id = "spooky.gloop",
            role = "Playful slime who oozes along the bottom of town",
            story = "Gloop is a lime-green slime who oozes down the low road at the bottom of town every morning, leaving a shiny trail that sparkles in the sun and sticks to everything else. He's Jelly's little brother and the messiest thing in Spooky Hollow, which is saying something. He loves Mud Day at the daycare with Sol more than his own birthday, and he can't see why Moss gets so upset about a little slime on the path. Secretly, he slows down by the pond every morning, because Moss is the one person in town who always notices him, even if it's only to shout.",
            wants = "For someone to think his trail is beautiful.",
            fear = "That everyone sees him as a mess to clean up.",
            quirk = "He blows slime bubbles when he giggles.",
            home = Place.HOLLOW, work = Place.HOLLOW, hangout = Place.DAYCARE,
            wake = 9, sleep = 22,
            lines = listOf("Splorp! Hi!", "It's not slime, it's SPARKLE.", "Moss! Morning! Oops.", "Sol, MUD DAY!", "Jelly, I'm fine! I'm sticky!"),
        ),
        Bio(
            id = "spooky.minty",
            role = "Shy little ghost who peeks out when there's a message",
            story = "Minty is a pale green ghost who smells faintly of peppermint and spends most of her day half-hidden behind doors, curtains and Clover. She peeks out whenever a message arrives, just for a second, in case it's for her. She has the loveliest singing voice in Pocketville, and the only ones who know are Diva, who teaches her in secret, and her best friend Clover. Then Streamz filmed her behind a tree and posted it as a 'REAL GHOST SIGHTING', and now strangers come to the Hollow just to stare, so Minty has stopped singing, even in the bath.",
            wants = "To sing one song in front of people without disappearing.",
            fear = "Being looked at by people who aren't really seeing her.",
            quirk = "She turns completely see-through whenever someone says her name loudly.",
            home = Place.HOLLOW, work = Place.HOLLOW, hangout = Place.WOODS,
            wake = 16, sleep = 1,
            lines = listOf("Oh! I... didn't see you.", "Is that... for me?", "Clover, hide with me?", "Streamz, please... no camera.", "La... la... never mind."),
        ),
        Bio(
            id = "spooky.jelly",
            role = "Sweet blob who wobbles on top of everything",
            story = "Jelly is a pink, wobbly blob who sits on top of the town's app icons like a bobble hat and wobbles with joy whenever anyone opens one. She's Gloop's big sister and spends a good part of every day wiping slime off things and apologising for it. She and Gel from the arcade are locked in the Great Niceness War, each trying to out-kind the other with bigger presents, warmer hugs and longer thank-you notes. Neither will admit it's a competition, and neither will lose.",
            wants = "To be the nicest blob in Pocketville, and to win, nicely.",
            fear = "That she's only nice because she's scared people won't like her otherwise.",
            quirk = "She wobbles in time to any music she hears.",
            home = Place.HOLLOW, work = Place.HOLLOW, hangout = Place.POND,
            wake = 8, sleep = 21,
            lines = listOf("Wobble wobble! Hello, friend!", "Gel, I made you a BIGGER card.", "Sorry about Gloop! Sorry!", "Peachy! Jiggle-hug!", "No, thank YOU! No, YOU!"),
        ),

        // ── Dino Daycare ─────────────────────────────────────────────────

        Bio(
            id = "dino.rex",
            role = "Dino Daycare's loudest roarer",
            story = "Rex roars when he's happy, roars when he's surprised and roars every single time someone plugs in a charger, because he's sure that's what chargers are for. He's the smallest T-rex at daycare, and he worked out early that being loud makes people look at you. He has told Sprout a hundred times that a dragon who blows bubbles isn't a real dino, mostly because he's jealous of how much everyone loves Sprout's bubbles. He has just found out that his plug-in roar makes Latte at the bakery jump out of her apron every morning, and he's been practising a quiet roar ever since.",
            wants = "To roar so well that someone asks him to teach them.",
            fear = "That if he's quiet, he'll disappear.",
            quirk = "He practises being gentle by roaring quietly into his own arms.",
            home = Place.DAYCARE, work = Place.DAYCARE, hangout = Place.PITCH,
            wake = 6, sleep = 19,
            lines = listOf("RAAAWR! Plugged in!", "Sprout, that's a bubble. Not a roar.", "Rosie! I'm being good!", "rawr. (That was quiet.)", "Latte... sorry. Little roar."),
        ),
        Bio(
            id = "dino.pip",
            role = "Curious little dino who climbs for better Wi-Fi",
            story = "Pip is the smallest dinosaur at the daycare and the most curious creature in Pocketville, and he has a theory that the Wi-Fi gets better the higher you go. So he climbs: chairs, shelves, the signal tower and, every afternoon, the Wi-Fi mast on Observatory Hill, where Puff from the bakery says the top swing is hers. Astro takes him on expeditions and lets him hold the compass, and he writes down everything she says in a notebook full of backwards letters. He wants to be a scientist, and he's afraid he's too small for anyone to take his questions seriously.",
            wants = "To discover something nobody has ever discovered, and name it after Astro.",
            fear = "That his questions are annoying.",
            quirk = "He licks a finger and holds it up to 'test the Wi-Fi'.",
            home = Place.DAYCARE, work = Place.DAYCARE, hangout = Place.OBSERVATORY,
            wake = 6, sleep = 19,
            lines = listOf("Why? Why? Okay, but why?", "Two bars! Higher!", "Puff, it's a public swing!", "Astro, is it a black hole?", "Can I hold the compass?"),
        ),
        Bio(
            id = "dino.rosie",
            role = "Dino Daycare's big sister and guardian of the app garden",
            story = "Rosie is the oldest dino at the daycare and takes care of everyone smaller than her, which is everyone. She stands guard over the town's app garden, the patch of tiled icons by the castle wall, and makes sure nobody stomps, sits or naps where they shouldn't. Her little brother Rex is the loudest thing in the building, and she has spent years quietly tidying up whatever he knocks over. She and Rosa have argued over the same tulip bed for a year, Rosa wanting to plant it and Rosie wanting to protect it, and neither has noticed they want the same thing.",
            wants = "One day where nobody needs her to sort anything out.",
            fear = "That she's turning into the grown-up before she's finished being a kid.",
            quirk = "She counts heads every time she walks into a room.",
            home = Place.DAYCARE, work = Place.DAYCARE, hangout = Place.CASTLE,
            wake = 6, sleep = 20,
            lines = listOf("Everyone here? One, two...", "Rex. Inside roar, please.", "Rosa, the tulips are GUARDED.", "No stomping on the apps!", "I've got it. I always do."),
        ),
        Bio(
            id = "dino.sol",
            role = "Stompy, sunny dino who climbs everything",
            story = "Sol is an orange dino who stomps, climbs and celebrates everything at full volume, and he loves the Build Yard more than anywhere, because there's always something tall to climb. Unfortunately, the tall things are usually Brick's half-built towers, and Sol has knocked down so many that Brick keeps a chart. Mud Day with Gloop is his favourite day of the year, and he plays tag with Sprout every afternoon. He knows people think he's a walking accident, and he tries so hard to be careful that he trips over his own trying.",
            wants = "To build something with Brick instead of knocking it down.",
            fear = "That he's too big and clumsy to be trusted with anything.",
            quirk = "He stomps twice and shouts 'Sol was here!' wherever he arrives.",
            home = Place.DAYCARE, work = Place.DAYCARE, hangout = Place.BUILD_YARD,
            wake = 7, sleep = 19,
            lines = listOf("STOMP! Sol was here!", "Brick! I didn't touch it! Much.", "Sprout, tag! You're it!", "Mud Day! MUD DAY!", "Sorry! Sorry! Sorry!"),
        ),

        // ── Arctic Crew ──────────────────────────────────────────────────

        Bio(
            id = "arctic.waddle",
            role = "Curious penguin who waddles the clock tower's ledge",
            story = "Waddle came south with the Arctic Crew because he'd heard Pocketville had a clock tower and he'd never seen one, and now he waddles back and forth along its ledge every day, examining every gear. He's mapping the whole town one waddle at a time, and he and Rumble are racing to reach the far corners first. His problem is that Sandy the fennec fox naps on the warm part of the clock, and Waddle steps on her tail about once an hour, always by accident, always with a very sincere apology. His little brother Pebble is the calmest penguin alive, and Waddle has no idea how they hatched from the same nest.",
            wants = "To draw the first complete map of Pocketville.",
            fear = "That he'll never fit anywhere as well as he fitted in the snow.",
            quirk = "He says 'hm, hm, hm' with every step when he's concentrating.",
            home = Place.ICE_RINK, work = Place.ICE_RINK, hangout = Place.SQUARE,
            wake = 6, sleep = 21,
            lines = listOf("Hm, hm, hm. What's this gear?", "Sorry, Sandy! Sorry! Tail!", "Rumble, I got here FIRST.", "Pebble, wake up, look!", "Map says left. Probably."),
        ),
        Bio(
            id = "arctic.pebble",
            role = "The chillest penguin in town",
            story = "Pebble hangs off the Big Battery like it's a cool rock in the sea, completely relaxed, whatever the percentage says. He has never panicked in his life, which drives Mochi, who panics at fifteen percent, to distraction, and the two of them have argued about whether to worry for a year. He slides everywhere on his belly, slowly, and visits the café every afternoon to sit beside Matcha in total silence, which they both consider a wonderful conversation. Underneath it all he misses the sound of the sea, and that is the one thing he never talks about.",
            wants = "For everyone to just breathe a bit more.",
            fear = "That being calm makes people think he doesn't care.",
            quirk = "He says 'it's fine' in exactly the same voice whether it's fine or not.",
            home = Place.ICE_RINK, work = Place.ICE_RINK, hangout = Place.CAFE,
            wake = 10, sleep = 21,
            lines = listOf("It's fine.", "Mochi. Breathe. It's charging.", "Slide... slide... there.", "Matcha. ...Matcha.", "Very chill. Very fine."),
        ),
        Bio(
            id = "arctic.flurry",
            role = "Shy arctic fox who naps on the app icons",
            story = "Flurry is an arctic fox with fur so white she disappears in the snow, which is exactly how she likes it. She came south to live near her cousin Sandy, a desert fox who is always too cold, and the two of them swap blankets and complaints every Sunday. Her favourite nap spot is on top of the town's app icons, where it's quiet and nobody looks up, except Swish, whose spinning basketball keeps bouncing off her head and once knocked her into the fountain. She has never shouted at anyone, but she has thought about it, a lot, mostly about Swish.",
            wants = "One nap spot in town where nothing ever bounces.",
            fear = "That speaking up will only make things worse.",
            quirk = "She curls her tail over her nose when she wants to be left alone.",
            home = Place.ICE_RINK, work = Place.ICE_RINK, hangout = Place.WOODS,
            wake = 9, sleep = 20,
            lines = listOf("Oh... hello.", "Swish... please... not here.", "Sandy, you're freezing. Here.", "...Shh. Napping.", "The snow's nice. Quiet."),
        ),
        Bio(
            id = "arctic.frost",
            role = "The Arctic Crew's polar bear postman, messages wrapped in snow",
            story = "Frost is a big, gentle polar bear who delivers messages wrapped in snow, so they arrive cool, crisp and slightly sparkly. He has never felt cold in his life, which he finds funny, and his cousin Snow, who has never felt warm, does not. He carves the ice sculptures for Lumi's winter ball and walks the snowy north road every morning with Snowcap, who is shy enough that Frost does the talking for both of them. He and Sizzle argue at the Winter Market every year about whether food should be hot or cold, and nobody has won yet.",
            wants = "For his cousin Snow to feel at home, and warm.",
            fear = "That he's too big to be gentle enough.",
            quirk = "He blows on everything to cool it down, even ice cream.",
            home = Place.ICE_RINK, work = Place.ICE_RINK, hangout = Place.CASTLE,
            wake = 5, sleep = 20,
            lines = listOf("Message! Fresh and frosty!", "Snow, take my jumper. Go on.", "Sizzle, it's MELTING. Stop.", "Snowcap, I'll do the talking.", "Brrr? Never heard of it."),
        ),

        // ── Bit Buddies ──────────────────────────────────────────────────

        Bio(
            id = "bits.byte",
            role = "Pixel cat who lives off the battery percentage",
            story = "Byte is a pixel cat made of exactly two hundred and fifty-six squares, and she nibbles a little of the Big Battery's percentage every hour, the way other cats nibble grass. She's the arcade's champion at every game with a cat in it, and quite a few without. Zap charges up on the same battery, and every time it runs low they blame each other; the argument has become so famous that Boss has scheduled a meeting about it. Her best friend Hop jumps about while she naps, and she thinks just being in the same room is the best kind of friendship.",
            wants = "To hold the high score on every single machine in the arcade.",
            fear = "That she's only a copy of a real cat.",
            quirk = "When she purrs, it comes out as tiny beeps.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.HQ,
            wake = 10, sleep = 1,
            lines = listOf("Beep-purr. Hi.", "Zap, battery's DOWN. Explain.", "High score? Mine.", "Hop! Player two!", "Nom. One percent. Yum."),
        ),
        Bio(
            id = "bits.glitch",
            role = "8-bit ghost who haunts the clock tower, glitching as he goes",
            story = "Glitch is a pixel ghost who flickers between frames and can't quite control which words come out right when he passes through something. He haunts the clock tower in the most polite way possible, mostly by tidying its gears. Last spring he drifted through a letter Tofu was carrying from Boss to Gran, and 'I LOVE YOU, MOTHER' came out the other side as 'I LOVE YOU, MOTHBALL'; Gran laughed for a week, but Tofu has hissed at him ever since. He didn't mean it, he never means it, and he has never worked out how to say sorry without the sorry glitching too.",
            wants = "For one apology to come out exactly right.",
            fear = "That he breaks everything he touches.",
            quirk = "He stutters on the letter S, so 'sorry' comes out 'ssss-sorry'.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.HOLLOW,
            wake = 18, sleep = 4,
            lines = listOf("H-h-hello! Glitch here.", "Ssss-sorry! Sorry. Ssorry.", "Tofu, it was an acc-accident!", "Boo! Ghost high five!", "Fzzt. Where am I? Oh. Clock."),
        ),
        Bio(
            id = "bits.hop",
            role = "8-bit frog who jumps between the signal bars",
            story = "Hop is a pixel frog who jumps exactly two squares at a time, never one, never three, and he does it everywhere: up the signal tower, across the arcade roof, along the stepping stones at the pond. He moved to Pocketville out of an old arcade cabinet and is very proud of being, as he puts it, 'a classic'. Lily at the pond says real frogs jump better, and Hop has challenged her to a jumping contest every Saturday for six months, and the score is level. Her little brother Moss thinks Hop is the coolest frog alive, which makes things complicated.",
            wants = "To be the best jumper in Pocketville, pixels or no pixels.",
            fear = "That he's old-fashioned and everyone will move on to newer frogs.",
            quirk = "He makes a little 'boop' with every jump.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.POND,
            wake = 7, sleep = 22,
            lines = listOf("Boop! Boop! Boop!", "Lily, rematch. Saturday.", "Two squares. Always two.", "Moss! Wanna see a classic?", "Player one, ready!"),
        ),
        Bio(
            id = "bits.gel",
            role = "8-bit blob who bounces from icon to icon",
            story = "Gel is a square blue blob who bounces from icon to icon and leaves a tiny thank-you note wherever she lands. She's the one at the arcade who notices when somebody's had a bad day, and she brings them a pixel cupcake that doesn't taste of anything but helps anyway. She and Jelly from the Hollow are fighting the Great Niceness War, trying to out-kind each other, and it has got so intense that Gloop has had to hide all the wrapping paper. Glitch never glitches around her, and she's the only one who has noticed why: he's calm when he's with her.",
            wants = "To give a present so nice that Jelly finally runs out of ideas.",
            fear = "That under all the kindness she's very competitive, and that isn't nice.",
            quirk = "She leaves a sticky note saying 'thanks!' on everything she bounces off.",
            home = Place.ARCADE, work = Place.ARCADE, hangout = Place.BAKERY,
            wake = 8, sleep = 21,
            lines = listOf("Boing! Thank you! Boing!", "Jelly, I made you a BIG card.", "Glitch, you're doing great.", "Pixel cupcake? It's free!", "No, thank YOU."),
        ),

        // ── Fox Den ──────────────────────────────────────────────────────

        Bio(
            id = "foxden.maple",
            role = "Mischief-maker of the Fox Den",
            story = "Maple is a red fox with a tail so fluffy she uses it as a scarf, a pillow and, on one occasion, a disguise. She swings from the Big Battery by her paws and grins in a way that makes everyone check their pockets. She has been 'borrowing' a honey pot from the Bear Cabin's windowsill every summer for three years, and she's been in a prank war with Cottie ever since she swapped Cottie's doormat for one that said 'GO AWAY'. Her family took Clover in when she was a tiny lost bunny in the woods, and Maple would stand up to anyone for her, even a bear.",
            wants = "To be the most legendary fox in Pocketville history.",
            fear = "That under all the tricks, she isn't very interesting.",
            quirk = "She winks before every prank, which is exactly how everyone knows.",
            home = Place.WOODS, work = Place.WOODS, hangout = Place.CABIN,
            wake = 8, sleep = 23,
            lines = listOf("Who, me? Never.", "Honey pot? What honey pot?", "Cottie! Nice doormat! Heh.", "Clover, stay close. I've got you.", "Watch this. *wink*"),
        ),
        Bio(
            id = "foxden.ember",
            role = "Fastest fox in the woods, first to every notification",
            story = "Ember is first to everything: first up, first to the bakery, first to every notification that lands in Pocketville. She races Zoom down Main Street every morning and usually wins to the bakery door, though Zoom says it doesn't count because she cuts through a garden. She's Maple's big sister and the responsible one, which she hates, because responsible is slow. Her only rival at catching notifications is Gloves the keeper, who is quieter, steadier and somehow always there first, and it is driving Ember quietly bananas.",
            wants = "To be first at something that really matters.",
            fear = "That if she ever slows down, she'll find out what she's been running from.",
            quirk = "She's already leaning forward before the race starts.",
            home = Place.WOODS, work = Place.SQUARE, hangout = Place.GARAGE,
            wake = 5, sleep = 21,
            lines = listOf("First! Again!", "Zoom, a garden is a road.", "Gloves, how did you GET there?", "Maple, put. It. Back.", "Ready, set... I'm gone."),
        ),
        Bio(
            id = "foxden.sandy",
            role = "Sleepy fennec fox with ears like sails",
            story = "Sandy is a fennec fox from the desert with ears bigger than the rest of her head, and she has been chilly since the day she arrived in Pocketville. She curls up on the sunny side of the clock tower every afternoon, on the warmest stone in town, and naps there like a sleepy loaf. Every hour Waddle the penguin comes along the ledge and steps on her tail, and every hour he apologises, and she has run out of ways to say 'it's fine' that sound like she means it. Her arctic cousin Flurry is always too warm, so every Sunday the two of them swap blankets and stories about the places they came from.",
            wants = "One completely warm, completely uninterrupted afternoon.",
            fear = "That she'll never feel at home anywhere that isn't hot.",
            quirk = "Her huge ears swivel toward every sound, even in her sleep.",
            home = Place.WOODS, work = Place.WOODS, hangout = Place.SQUARE,
            wake = 11, sleep = 20,
            lines = listOf("Mmm... sunny spot... mine.", "Waddle. My TAIL.", "Flurry, swap blankets?", "Zzz... is it summer yet?", "Too cold. Okay. Nap."),
        ),
        Bio(
            id = "foxden.clover",
            role = "Shy bunny raised by foxes, the Fox Den's best friend",
            story = "Clover was found as a tiny bunny under a clover patch in the woods, and Maple's family took her in without a second thought. She grew up with fox brothers and sisters and fox stories, and she is, in every way that counts, a Fox Den kid with long ears. When she was little, Bao from the bakery joked to a crowd that a bunny who lives with foxes is 'basically a fox', and Clover has been hiding behind app icons ever since. Her best friend is Minty, the shy little ghost, and the two of them have a secret language made entirely of blinks.",
            wants = "To feel she belongs in both places, the den and the bakery.",
            fear = "That she doesn't completely belong anywhere.",
            quirk = "She hides behind the nearest app icon whenever someone new says hi.",
            home = Place.WOODS, work = Place.WOODS, hangout = Place.HOLLOW,
            wake = 7, sleep = 20,
            lines = listOf("Oh! Um... hi.", "Maple? Where'd you go?", "Minty... blink blink?", "Bao... it's okay. I guess.", "Puff's buns are... nice."),
        ),
    ).plus(AnimalBible.bios).plus(WorkBible.bios).associateBy { it.id }

    val bonds: List<Bond> = listOf(

        // ═════════════ Family, friends and the people they look up to ═════════════

        // Habesha Friends
        Bond(
            "habesha.selam", "habesha.yonas", Tie.FAMILY,
            "Selam is Yonas's big sister. She has woken him with the smell of roasting beans every day of his life, and he has never once been late for baraka.",
            listOf(
                Scene(Together.COFFEE, "Selam pours Yonas the first cup. He's awake before it touches the table."),
                Scene(Together.NAP, "Yonas dozes on Selam's shoulder through the second round."),
                Scene(Together.HUG, "Selam tucks Yonas's gabi tighter. He pretends not to notice."),
            ),
        ),
        Bond(
            "habesha.abel", "habesha.liya", Tie.FAMILY,
            "Cousins who grew up in the same compound. Abel taught Liya to dance, and Liya keeps trying to teach Abel to ask 'why' before he leaps.",
            listOf(
                Scene(Together.DANCE, "Abel and Liya dance eskista in the courtyard. Liya's shoulders win."),
                Scene(Together.CHAT, "Liya asks Abel why he's sulking about Flex. Abel just bounces a shoulder."),
                Scene(Together.HIGHFIVE, "Abel and Liya high-five by the Meskel bonfire."),
            ),
        ),
        Bond(
            "habesha.liya", "habesha.selam", Tie.MENTOR,
            "Liya wants to pour her own jebena one day, and Selam is teaching her every step, from washing the green beans to the long, unbroken pour.",
            listOf(
                Scene(Together.COFFEE, "Selam shows Liya how to pour from high up. Liya splashes. They laugh."),
                Scene(Together.COOK, "Liya and Selam roast beans together. The whole street smells of buna."),
                Scene(Together.CHAT, "Liya asks why there are three rounds. Selam tells her about Grandma."),
            ),
        ),
        Bond(
            "habesha.selam", "pixeltown.gran", Tie.FRIENDS,
            "Gran knitted a cosy for Selam's jebena, and Selam saves Gran the best cushion at every buna. They swap recipes and grandmother stories.",
            listOf(
                Scene(Together.COFFEE, "Gran brings biscuits to Selam's buna. Selam pours her the first cup."),
                Scene(Together.COOK, "Selam teaches Gran to make injera. Gran's first one comes out square."),
                Scene(Together.HUG, "Gran hugs Selam. One smells of incense, the other of biscuits."),
            ),
        ),
        Bond(
            "habesha.abel", "kickabout.rocket", Tie.FRIENDS,
            "Abel taught Rocket an eskista shoulder bounce for his goal celebrations, and Rocket credits Abel out loud every single time he does it.",
            listOf(
                Scene(Together.DANCE, "Rocket scores and does Abel's shoulder dance. Abel joins in."),
                Scene(Together.HIGHFIVE, "Abel and Rocket high-five. Both sets of shoulders bounce."),
                Scene(Together.FOOTBALL, "Abel joins Rocket's kickabout and dances past everybody."),
            ),
        ),
        Bond(
            "habesha.liya", "garage.beep", Tie.FRIENDS,
            "Every morning Beep and Liya do the post round together, her flowers riding in his boot, and they have never missed a doorstep.",
            listOf(
                Scene(Together.CHAT, "Beep honks, Liya hops out with flowers. Delivered in record time."),
                Scene(Together.HIGHFIVE, "Beep and Liya finish the round with a horn-honk high five."),
                Scene(Together.COFFEE, "Liya saves Beep a cup of buna. He mostly just smells it. Happily."),
            ),
        ),
        Bond(
            "habesha.yonas", "cafe.matcha", Tie.FRIENDS,
            "The two calmest people in Pocketville, who met in a queue that neither of them was in any hurry to reach the front of.",
            listOf(
                Scene(Together.COFFEE, "Yonas brings buna, Matcha brings tea. Neither drinks fast."),
                Scene(Together.NAP, "Matcha and Yonas sit very still. Then very still with eyes closed."),
                Scene(Together.CHAT, "Yonas tells Matcha a Grandpa story. They both doze off mid-way."),
            ),
        ),

        // Kickabout FC & Hoop Squad
        Bond(
            "kickabout.dribbles", "kickabout.rocket", Tie.BEST_FRIENDS,
            "Dribbles sets them up and Rocket knocks them in, and they have done the same goal handshake since they were five. It has forty-seven steps.",
            listOf(
                Scene(Together.FOOTBALL, "Dribbles beats three players and lays it off. Rocket scores. Obviously."),
                Scene(Together.HIGHFIVE, "Dribbles and Rocket do the 47-step handshake. Kickoff waits."),
                Scene(Together.TAG, "Rocket and Dribbles race to the ice-cream van. Dribbles dribbles there."),
            ),
        ),
        Bond(
            "kickabout.gloves", "kickabout.skipper", Tie.MENTOR,
            "Skipper found Gloves catching falling leaves in the park and handed her his old keeper gloves. She has been trying to be as brave as him ever since.",
            listOf(
                Scene(Together.FOOTBALL, "Skipper takes shots at Gloves until sunset. She saves nearly all of them."),
                Scene(Together.HIGHFIVE, "Gloves makes a big save. Skipper is first there to high-five her."),
                Scene(Together.CHAT, "Skipper tells Gloves she's the best keeper in town. Gloves turns pink."),
            ),
        ),
        Bond(
            "hoops.swish", "hoops.alley", Tie.BEST_FRIENDS,
            "Swish does the tricks and Alley sees the feelings underneath them. Alley is the only one who ever asks Swish how she really is.",
            listOf(
                Scene(Together.CHAT, "Alley asks Swish how she's really doing. Swish stops spinning the ball."),
                Scene(Together.HIGHFIVE, "Alley lobs, Swish catches it one-handed and scores. Huge high five."),
                Scene(Together.TAG, "Swish and Alley play tag round the hoops. Swish cheats. Alley lets her."),
            ),
        ),
        Bond(
            "hoops.dunk", "hoops.coach", Tie.MENTOR,
            "Coach found Dunk dunking a tennis ball into a bin at the bus stop and told him he had a wonderful heart. Dunk has followed him around ever since.",
            listOf(
                Scene(Together.CHAT, "Coach tells Dunk his jump shot is terrible. Dunk beams. Coach almost smiles."),
                Scene(Together.HIGHFIVE, "Dunk lands one on the lowered hoop. Coach's high five is very quick."),
                Scene(Together.HUG, "Dunk hugs Coach after practice. Coach says 'Hmph' and pats him twice."),
            ),
        ),
        Bond(
            "hoops.alley", "kickabout.gloves", Tie.FRIENDS,
            "Across the great park war, they sit on the fence between the pitch and the court after practice, say almost nothing for an hour, and both call it a great chat.",
            listOf(
                Scene(Together.CHAT, "Alley and Gloves sit on the fence. Two words each. A great chat."),
                Scene(Together.HIGHFIVE, "Gloves catches Alley's wild pass. A very quiet high five."),
                Scene(Together.COFFEE, "Alley and Gloves share a hot chocolate on the fence at dusk."),
            ),
        ),
        Bond(
            "hoops.coach", "pixelstars.general", Tie.FRIENDS,
            "Two grumpy old men who play checkers every Sunday and argue about everything, which is how they know they're friends.",
            listOf(
                Scene(Together.CHAT, "The General and Coach argue about the weather. They agree it's wrong."),
                Scene(Together.COFFEE, "Coach and the General drink strong tea and complain about whistles."),
                Scene(Together.HIGHFIVE, "Coach and the General shake hands after checkers. Very firm. Very long."),
            ),
        ),

        // Block Buddies
        Bond(
            "blocks.brick", "blocks.bolt", Tie.FAMILY,
            "They came out of the same box, and Brick has clicked Bolt back together after every fall since. He grumbles the whole time and never misses a piece.",
            listOf(
                Scene(Together.HUG, "Bolt falls apart. Brick clicks him back together, grumbling, very gently."),
                Scene(Together.CHAT, "Brick lectures Bolt about flying near trees. Bolt flies into a tree."),
                Scene(Together.HIGHFIVE, "Bolt lands a perfect jump. Brick's high five is small and proud."),
            ),
        ),
        Bond(
            "blocks.waffle", "bears.honey", Tie.FRIENDS,
            "Every pancake Waffle has ever flipped has had Honey's honey on it, and every Monday they swap a jar for a stack.",
            listOf(
                Scene(Together.COOK, "Waffle flips, Honey drizzles. The Build Yard smells like Sunday."),
                Scene(Together.CHAT, "Honey and Waffle swap a jar for a stack, same as every Monday."),
                Scene(Together.HUG, "Waffle hugs Honey. Now they're both a bit sticky."),
            ),
        ),
        Bond(
            "blocks.bolt", "heroes.zap", Tie.MENTOR,
            "Zap once picked up Bolt's pieces after a fall and told him real heroes are just the ones who keep getting up. Bolt has trained on the HQ steps every day since.",
            listOf(
                Scene(Together.HIGHFIVE, "Zap high-fives Bolt. Bolt's arm falls off. Still counts."),
                Scene(Together.CHAT, "Bolt asks Zap about the Blackout. Zap tells it. A bit differently."),
                Scene(Together.TAG, "Zap and Bolt race round HQ. Bolt loses a leg. Keeps going."),
            ),
        ),
        Bond(
            "blocks.brick", "pixeltown.boss", Tie.FRIENDS,
            "Two grumps who respect a deadline. Brick builds Boss's filing cabinets and Boss pays on time, which they both find deeply moving.",
            listOf(
                Scene(Together.CHAT, "Boss and Brick discuss a deadline. Both look almost happy."),
                Scene(Together.COFFEE, "Boss and Brick drink black coffee in silence. A perfect meeting."),
                Scene(Together.HIGHFIVE, "Boss and Brick shake on a deal. Very firm. Nobody smiles. Much."),
            ),
        ),
        Bond(
            "blocks.beats", "pixelstars.flex", Tie.BEST_FRIENDS,
            "They built their first speaker out of a biscuit tin and still keep it for luck. Beats makes the music, Flex makes the words, and neither works alone.",
            listOf(
                Scene(Together.DANCE, "Beats drops a beat, Flex drops a verse. The Build Yard bounces."),
                Scene(Together.HIGHFIVE, "Flex and Beats finish a new track and high-five the old biscuit tin."),
                Scene(Together.CHAT, "Beats asks Flex about Abel's dance. Flex changes the subject."),
            ),
        ),

        // Pixel Town & Pixel Stars
        Bond(
            "pixeltown.boss", "pixeltown.gran", Tie.FAMILY,
            "Boss is Gran's son, and however many meetings he holds, she still calls him 'Pumpkin' in front of everyone.",
            listOf(
                Scene(Together.CHAT, "Gran calls Boss 'Pumpkin' in front of a client. Boss loosens his tie."),
                Scene(Together.HUG, "Gran straightens Boss's collar and hugs him. He allows it. Briefly."),
                Scene(Together.COFFEE, "Boss and Gran have tea in his office. No meeting. Just tea."),
            ),
        ),
        Bond(
            "pixeltown.gran", "pixeltown.sizzle", Tie.FAMILY,
            "Sizzle is Gran's grandson, and every recipe on his cart started in her kitchen. She pretends not to know he's still using them.",
            listOf(
                Scene(Together.COOK, "Gran and Sizzle cook pancakes together. Gran's are rounder. Shh."),
                Scene(Together.HUG, "Sizzle brings Gran the first pancake of the day. She hugs him."),
                Scene(Together.CHAT, "Gran asks Sizzle if that's her recipe. Sizzle whistles at the sky."),
            ),
        ),
        Bond(
            "pixeltown.sizzle", "bakery.bao", Tie.FRIENDS,
            "The two biggest jokers in town, who swap kitchen pranks every Friday and have never once let the other win.",
            listOf(
                Scene(Together.COOK, "Sizzle and Bao cook a giant bun-pancake. Nobody knows what it is."),
                Scene(Together.CHAT, "Bao and Sizzle trade jokes. Both laugh hardest at their own."),
                Scene(Together.HIGHFIVE, "Sizzle and Bao pull off a prank on Boss. Floury high five."),
            ),
        ),
        Bond(
            "pixeltown.gran", "bears.honey", Tie.FRIENDS,
            "Two people who show love with food. Gran trades biscuits for honey every Friday, and they have never once kept count.",
            listOf(
                Scene(Together.COFFEE, "Gran and Honey have tea with honey and biscuits. Lots of both."),
                Scene(Together.CHAT, "Honey tells Gran about Maple. Gran laughs and hands her a biscuit."),
                Scene(Together.COOK, "Gran and Honey bake honey biscuits for the whole street."),
            ),
        ),
        Bond(
            "dino.pip", "pixeltown.astro", Tie.MENTOR,
            "Astro takes Pip on expeditions and lets him hold the compass, and Pip writes down every word she says in a notebook full of backwards letters.",
            listOf(
                Scene(Together.CHAT, "Astro tells Pip the sky-hole is a black hole. Pip writes it down."),
                Scene(Together.HIGHFIVE, "Pip spots a shooting star first. Astro gives him a high five."),
                Scene(Together.TAG, "Astro and Pip race up Observatory Hill. Pip carries the compass."),
            ),
        ),
        Bond(
            "pixeltown.astro", "arctic.waddle", Tie.FRIENDS,
            "Two explorers who map different things, Waddle the ground and Astro the sky, and meet in the middle at the observatory once a week.",
            listOf(
                Scene(Together.CHAT, "Waddle shows Astro his map. Astro adds the stars."),
                Scene(Together.HIGHFIVE, "Astro and Waddle find a new star. Flipper high five."),
                Scene(Together.COFFEE, "Waddle asks what's past the edge of town. 'Fascinating,' says Astro."),
            ),
        ),
        Bond(
            "pixelstars.diva", "pixelstars.general", Tie.FAMILY,
            "The General is Diva's dad. He has never missed one of her concerts and has never once admitted to crying at the encore.",
            listOf(
                Scene(Together.HUG, "Diva hugs the General after her show. His eyes are 'just windy'."),
                Scene(Together.CHAT, "The General inspects Diva's microphone stand. It is in perfect order."),
                Scene(Together.DANCE, "Diva gets the General to dance. Two very stiff steps. She's delighted."),
            ),
        ),
        Bond(
            "pond.sunny", "pixelstars.diva", Tie.MENTOR,
            "Sunny wants to be a singer more than anything, and Diva has started teaching her to sing from the belly, not the beak.",
            listOf(
                Scene(Together.DANCE, "Diva teaches Sunny a stage twirl. Sunny spins into the curtain."),
                Scene(Together.CHAT, "Diva tells Sunny to breathe from the belly. Sunny chirps from it."),
                Scene(Together.HIGHFIVE, "Sunny hits the high note. Diva high-fives her, then wipes an eye."),
            ),
        ),
        Bond(
            "pixelstars.diva", "spooky.minty", Tie.FRIENDS,
            "Diva gives Minty secret singing lessons in the Hollow, the only place either of them can sing without anyone watching.",
            listOf(
                Scene(Together.CHAT, "Diva teaches Minty a scale. Minty sings it into her sleeve."),
                Scene(Together.HUG, "Minty sings a whole verse. Diva hugs her, very softly."),
                Scene(Together.DANCE, "Diva and Minty sway to a song only they can hear."),
            ),
        ),
        Bond(
            "pixelstars.streamz", "kickabout.rocket", Tie.FRIENDS,
            "Rocket's celebrations are Streamz's favourite thing to film, and Streamz is the only one in town who cheers louder than Rocket.",
            listOf(
                Scene(Together.HIGHFIVE, "Rocket scores and slides straight into Streamz's camera. Chat explodes."),
                Scene(Together.DANCE, "Streamz and Rocket invent a new celebration dance. It's very loud."),
                Scene(Together.CHAT, "Streamz asks Rocket to do the knee slide again. He's already sliding."),
            ),
        ),
        Bond(
            "pixelstars.streamz", "cafe.mocha", Tie.FRIENDS,
            "Mocha has the news and Streamz has the camera, and they trade stories like trading cards. Together they're the fastest news in town, and the least careful.",
            listOf(
                Scene(Together.CHAT, "Mocha whispers news to Streamz. It's live within a minute."),
                Scene(Together.COFFEE, "Streamz films Mocha making coffee. Chat orders forty lattes."),
                Scene(Together.HIGHFIVE, "Mocha and Streamz high-five over a big scoop. Somewhere, someone sighs."),
            ),
        ),

        // Midnight Mews & Pocket Heroes
        Bond(
            "midnight.sesame", "midnight.mochi", Tie.FAMILY,
            "Sesame is Mochi's big sister, and for all her sleeping, she has never once slept through the sound of Mochi crying.",
            listOf(
                Scene(Together.NAP, "Sesame curls round Mochi on the clock tower. Mochi stops worrying."),
                Scene(Together.HUG, "Mochi panics about the battery. Sesame licks her ear till she's calm."),
                Scene(Together.CHAT, "Sesame tells Mochi it's charging. Mochi asks twelve more times."),
            ),
        ),
        Bond(
            "midnight.tofu", "midnight.ginger", Tie.BEST_FRIENDS,
            "Tofu is careful and Ginger is chaos, and they have shared the same sunny windowsill since they were kittens.",
            listOf(
                Scene(Together.NAP, "Tofu and Ginger nap in one round orange-and-white heap."),
                Scene(Together.TAG, "Ginger chases Tofu across the square. Tofu never drops the letter."),
                Scene(Together.CHAT, "Tofu tells Ginger to get off the mail. Ginger sits on it harder."),
            ),
        ),
        Bond(
            "midnight.ginger", "heroes.shadow", Tie.MENTOR,
            "Ginger has watched Shadow leap from the clock tower to the library roof a hundred times and wants to be the second cat in history to do it.",
            listOf(
                Scene(Together.TAG, "Ginger races Shadow across the rooftops. Shadow lets her get close."),
                Scene(Together.HIGHFIVE, "Ginger lands her first big leap. Shadow is waiting, paw up."),
                Scene(Together.CHAT, "Shadow shows Ginger how to land silently. She lands with a thud."),
            ),
        ),
        Bond(
            "heroes.nova", "heroes.shadow", Tie.BEST_FRIENDS,
            "Nova is the fastest hero and Shadow the quietest, and Shadow is the only one who has ever seen her stand still.",
            listOf(
                Scene(Together.CHAT, "Nova and Shadow sit on the HQ roof. Nova actually sits still. A minute."),
                Scene(Together.TAG, "Nova and Shadow race over the rooftops. Nova wins. Shadow doesn't mind."),
                Scene(Together.HIGHFIVE, "Shadow and Nova finish a rescue with a silent high five."),
            ),
        ),
        Bond(
            "heroes.zap", "heroes.nova", Tie.FRIENDS,
            "Teammates at Hero HQ: Zap is the strongest and Nova the fastest, and they have raced each other to every emergency for years.",
            listOf(
                Scene(Together.TAG, "Zap and Nova race to a rescue. Nova wins. Zap says he let her."),
                Scene(Together.HIGHFIVE, "Zap and Nova high-five in mid-air. It crackles."),
                Scene(Together.CHAT, "Nova tells Zap he talks too much. Zap talks about it."),
            ),
        ),
        Bond(
            "heroes.zap", "heroes.biscuit", Tie.MENTOR,
            "Zap looks up to Captain Biscuit and still can't work out how someone who naps that much is always right when it matters.",
            listOf(
                Scene(Together.CHAT, "Biscuit tells Zap to breathe before he flies. Zap breathes. Flies."),
                Scene(Together.NAP, "Zap tries one of Biscuit's strategic naps. It lasts four seconds."),
                Scene(Together.HIGHFIVE, "Biscuit wakes just in time to high-five Zap. Always just in time."),
            ),
        ),
        Bond(
            "heroes.biscuit", "bears.cocoa", Tie.FAMILY,
            "Cousins who grew up napping in the same bear-shaped dent in the cabin sofa. Biscuit left to be a hero, Cocoa stayed, and they still nap back to back on Sundays.",
            listOf(
                Scene(Together.NAP, "Biscuit and Cocoa nap back to back on the cabin porch. Snoring in tune."),
                Scene(Together.HUG, "Biscuit visits the cabin. Cocoa hugs him without opening his eyes."),
                Scene(Together.COFFEE, "Cocoa makes Biscuit a mug of cocoa. Neither finishes it."),
            ),
        ),

        // Frost & Fable
        Bond(
            "court.lumi", "court.rosa", Tie.FAMILY,
            "Sisters from the Frost Castle: Lumi is ice, order and early; Rosa is roses, mess and late. Each would walk through a blizzard for the other.",
            listOf(
                Scene(Together.CHAT, "Lumi tells Rosa to tidy her vines. Rosa plants one in Lumi's crown."),
                Scene(Together.HUG, "Rosa hugs Lumi until her frost melts a little."),
                Scene(Together.DANCE, "Lumi and Rosa twirl round the castle hall, one frosty, one flowery."),
            ),
        ),
        Bond(
            "court.sprout", "court.pudding", Tie.MENTOR,
            "Sprout thinks Sir Pudding is the bravest knight who ever lived, and follows him so closely that he trips over Pudding's cape twice a day.",
            listOf(
                Scene(Together.TAG, "Sprout follows Pudding round the castle. Pudding pretends not to see."),
                Scene(Together.HUG, "Pudding gives Sprout a tiny wooden sword. Sprout bubbles with joy."),
                Scene(Together.CHAT, "Sprout asks Pudding about the Blackout. Pudding just smiles."),
            ),
        ),
        Bond(
            "court.pudding", "kickabout.gloves", Tie.FRIENDS,
            "Two shy guardians, a knight and a keeper, who found out they could sit together for an hour without speaking and both go home feeling better.",
            listOf(
                Scene(Together.CHAT, "Pudding and Gloves watch the sunset. Four words are said. Lovely."),
                Scene(Together.FOOTBALL, "Pudding takes a penalty. Gloves saves it. Pudding bows to her."),
                Scene(Together.HIGHFIVE, "Gloves and Pudding high-five very quietly after a day of guarding."),
            ),
        ),
        Bond(
            "court.lumi", "arctic.frost", Tie.FRIENDS,
            "Frost carves the ice sculptures for Lumi's winter ball, and he's the only one in town who arrives early to everything, which Lumi adores.",
            listOf(
                Scene(Together.CHAT, "Frost arrives early. Lumi nearly cries with joy."),
                Scene(Together.HIGHFIVE, "Frost and Lumi finish an ice swan. A frosty high five."),
                Scene(Together.DANCE, "Lumi and Frost skate a slow waltz across the rink."),
            ),
        ),
        Bond(
            "court.rosa", "street.mossy", Tie.FRIENDS,
            "Gardeners who swap cuttings over the fence: half of Mossy's roses are Rosa's, and half of Rosa's sweet peas are Mossy's.",
            listOf(
                Scene(Together.CHAT, "Rosa and Mossy swap cuttings and gossip about greenfly."),
                Scene(Together.COOK, "Rosa and Mossy make rose-petal jam. It's mostly sugar."),
                Scene(Together.HUG, "Mossy shows Rosa a new rose. Rosa introduces herself to it."),
            ),
        ),
        Bond(
            "court.sprout", "dino.sol", Tie.FRIENDS,
            "Sol and Sprout play tag at daycare every afternoon. Sol stomps, Sprout bubbles, and both of them fall over a lot.",
            listOf(
                Scene(Together.TAG, "Sol chases Sprout round daycare. Bubbles, stomps, and both fall over."),
                Scene(Together.HUG, "Sprout hugs Sol after a tumble. Bubbles everywhere."),
                Scene(Together.HIGHFIVE, "Sol and Sprout high-five. Sprout falls over. Sol helps him up."),
            ),
        ),

        // Tiny Garage & Cozy Street
        Bond(
            "garage.zoom", "garage.bubbles", Tie.FAMILY,
            "Zoom is the fastest car in town, except when he's driving beside his little sister Bubbles, when he goes exactly as slowly as she likes.",
            listOf(
                Scene(Together.NAP, "Zoom parks beside Bubbles while she naps. He doesn't rev once."),
                Scene(Together.CHAT, "Bubbles shows Zoom a cloud. Zoom stops. It is a very good cloud."),
                Scene(Together.HUG, "Zoom bumps Bubbles gently, bumper to bumper. That's a car hug."),
            ),
        ),
        Bond(
            "garage.bubbles", "street.mossy", Tie.BEST_FRIENDS,
            "Mossy planted the daisy on Bubbles's roof and checks on it every morning, and Bubbles naps in Mossy's garden every afternoon.",
            listOf(
                Scene(Together.NAP, "Bubbles naps in Mossy's garden. Bees buzz round her daisy."),
                Scene(Together.HUG, "Mossy shows Bubbles her daisy is growing back. Bubbles is wide awake."),
                Scene(Together.CHAT, "Mossy and Bubbles talk about nothing much, slowly, all afternoon."),
            ),
        ),
        Bond(
            "garage.rumble", "pond.moss", Tie.FRIENDS,
            "Two explorers who met at the bottom of the same muddy ditch. Moss finds the little things, Rumble finds the big ones, and they share one map.",
            listOf(
                Scene(Together.TAG, "Rumble and Moss race to the big puddle. Moss hops in first."),
                Scene(Together.CHAT, "Moss shows Rumble his mystery key. Rumble adds a '?' to the map."),
                Scene(Together.HIGHFIVE, "Rumble and Moss find a new path. Wheel-to-hand high five."),
            ),
        ),
        Bond(
            "garage.beep", "garage.rumble", Tie.FRIENDS,
            "Garage mates who swap directions: Beep knows every road in town, and Rumble knows every place that isn't one.",
            listOf(
                Scene(Together.CHAT, "Beep and Rumble argue about a shortcut. Both are right."),
                Scene(Together.TAG, "Beep and Rumble race home. Rumble goes over the hill."),
                Scene(Together.HIGHFIVE, "Beep honks, Rumble rumbles. A car high five."),
            ),
        ),
        Bond(
            "street.cottie", "street.mossy", Tie.FRIENDS,
            "Next-door neighbours on Cozy Street. Mossy covers for Cottie's pranks, and Cottie keeps Mossy laughing on rainy days.",
            listOf(
                Scene(Together.CHAT, "Cottie tells Mossy her newest prank. Mossy pretends to disapprove."),
                Scene(Together.HUG, "Mossy grows a rose over Cottie's door. Cottie's chimney puffs hearts."),
                Scene(Together.COOK, "Cottie and Mossy bake a pie on the doorstep. It's mostly crust."),
            ),
        ),
        Bond(
            "street.timber", "bears.cocoa", Tie.FRIENDS,
            "Cocoa has fallen asleep on Timber's hearth rug at least a thousand times, and Timber has never once woken him.",
            listOf(
                Scene(Together.NAP, "Cocoa naps on Timber's rug by the fire. Timber crackles softly."),
                Scene(Together.COFFEE, "Timber warms Cocoa's mug for the third time tonight."),
                Scene(Together.CHAT, "Cocoa and Timber agree winter is the best season, then nod off."),
            ),
        ),
        Bond(
            "street.timber", "street.snowcap", Tie.FRIENDS,
            "Every evening Snowcap comes in off the cold north road, and Timber warms his mittens by the fire, no questions asked.",
            listOf(
                Scene(Together.COFFEE, "Timber warms Snowcap's mittens and a mug of cocoa."),
                Scene(Together.CHAT, "Snowcap tells Timber about the mountains. Timber crackles kindly."),
                Scene(Together.NAP, "Snowcap falls asleep by Timber's fire. His roof snow stays put."),
            ),
        ),
        Bond(
            "street.snowcap", "arctic.frost", Tie.FRIENDS,
            "They walk the snowy north road together every morning. Frost does the talking, and Snowcap finally has a friend who doesn't need him to.",
            listOf(
                Scene(Together.CHAT, "Frost chats all the way up the north road. Snowcap smiles into his scarf."),
                Scene(Together.HUG, "Frost hugs Snowcap. A little roof snow slides off. Happy snow."),
                Scene(Together.TAG, "Frost and Snowcap race the last stretch of the snowy road. Snowcap wins!"),
            ),
        ),

        // Boba Café & Bunny Bakery
        Bond(
            "cafe.taro", "cafe.fizz", Tie.BEST_FRIENDS,
            "Taro keeps the café silly and Fizz keeps it sweet, and they have finished each other's sentences since their very first shift.",
            listOf(
                Scene(Together.DANCE, "Taro and Fizz dance behind the counter. Pearls jiggle, bubbles pop."),
                Scene(Together.HIGHFIVE, "Fizz and Taro high-five over a perfect order."),
                Scene(Together.CHAT, "Taro and Fizz finish each other's sentences. And each other's drinks."),
            ),
        ),
        Bond(
            "cafe.matcha", "cafe.mocha", Tie.FRIENDS,
            "Matcha is the only one who can calm Mocha down, and Mocha is the only one who can get Matcha anywhere on time. Almost.",
            listOf(
                Scene(Together.COFFEE, "Matcha hands Mocha a warm milk. Mocha's gossip slows to a whisper."),
                Scene(Together.CHAT, "Mocha tells Matcha everything. Matcha listens to all of it. Slowly."),
                Scene(Together.NAP, "Mocha falls asleep on Matcha's shoulder mid-sentence. A first."),
            ),
        ),
        Bond(
            "cafe.matcha", "arctic.pebble", Tie.FRIENDS,
            "Pebble sits beside Matcha in the café every afternoon in total silence, which both of them consider a wonderful conversation.",
            listOf(
                Scene(Together.COFFEE, "Pebble and Matcha sip tea. Nobody says a word. Perfect."),
                Scene(Together.NAP, "Pebble and Matcha close their eyes together. Just resting."),
                Scene(Together.CHAT, "Matcha says 'Mmm.' Pebble says 'Mmm.' They understand each other."),
            ),
        ),
        Bond(
            "cafe.taro", "bears.bamboo", Tie.FRIENDS,
            "They hang off the Big Battery side by side on their breaks, and Bamboo has only nibbled Taro's straw twice.",
            listOf(
                Scene(Together.CHAT, "Taro and Bamboo hang off the Big Battery and swap snacks."),
                Scene(Together.HIGHFIVE, "Bamboo high-fives Taro. Taro's pearls jiggle."),
                Scene(Together.NAP, "Bamboo naps on the Big Battery. Taro guards her own straw."),
            ),
        ),
        Bond(
            "cafe.fizz", "bakery.latte", Tie.FRIENDS,
            "Behind the bakery bins every evening, Fizz swaps café syrup for Latte's leftover pastries. It is the best-kept secret of the breakfast war.",
            listOf(
                Scene(Together.CHAT, "Fizz and Latte swap secrets and syrup behind the bins. Shh."),
                Scene(Together.HUG, "Latte gives Fizz a cinnamon roll. Fizz fizzes all over."),
                Scene(Together.COOK, "Fizz and Latte invent a peach cinnamon roll. Nobody can ever know."),
            ),
        ),
        Bond(
            "bakery.puff", "bakery.latte", Tie.FAMILY,
            "Puff is the eldest bakery bunny and Latte the youngest. Puff worries about her every hour, and Latte pretends she doesn't need it.",
            listOf(
                Scene(Together.HUG, "Puff hugs Latte with floury paws. Now they're both floury."),
                Scene(Together.CHAT, "Puff asks Latte if she's eaten. Latte hides a roll behind her ear."),
                Scene(Together.COOK, "Puff and Latte bake the morning loaves. Latte's are perfect. Again."),
            ),
        ),
        Bond(
            "bakery.bao", "bakery.momo", Tie.FAMILY,
            "Bao is Momo's younger brother. He pranks her daily and covers for her every time she falls asleep on the dough.",
            listOf(
                Scene(Together.CHAT, "Bao tells a customer Momo is 'proving the dough'. Momo is snoring."),
                Scene(Together.NAP, "Momo naps on the dough. Bao puts a tiny chef's hat on her."),
                Scene(Together.COOK, "Bao and Momo fold buns together. His are funny. Hers are perfect."),
            ),
        ),
        Bond(
            "bakery.puff", "foxden.clover", Tie.FRIENDS,
            "Puff is the bakery bunny who has always been kind to Clover, saving her the warm end of every loaf and never once mentioning foxes.",
            listOf(
                Scene(Together.COOK, "Puff teaches Clover to shape a loaf. Clover's has fox ears."),
                Scene(Together.HUG, "Puff gives Clover a floury hug. Clover peeks out from behind her."),
                Scene(Together.CHAT, "Puff tells Clover she's welcome any time. Clover hides. And smiles."),
            ),
        ),
        Bond(
            "bakery.momo", "foxden.sandy", Tie.FRIENDS,
            "Nap buddies on the clock tower: Sandy takes the sunny stone, Momo takes the shady one, and they snore in turns.",
            listOf(
                Scene(Together.NAP, "Sandy and Momo nap on the clock tower. They snore in turns."),
                Scene(Together.CHAT, "Momo mumbles a recipe in her sleep. Sandy's ears catch every word."),
                Scene(Together.HUG, "Momo brings Sandy a warm roll to curl round. Sandy purrs. Foxes can."),
            ),
        ),

        // Pond Party
        Bond(
            "pond.lily", "pond.moss", Tie.FAMILY,
            "Lily is Moss's big sister and has spent her whole life pulling him out of things he hopped into.",
            listOf(
                Scene(Together.HUG, "Lily pulls Moss out of a flowerpot. She hugs him. Then scolds him."),
                Scene(Together.TAG, "Moss and Lily play leapfrog across the lily pads."),
                Scene(Together.CHAT, "Moss shows Lily his jar of interesting things. She acts amazed."),
            ),
        ),
        Bond(
            "pond.peachy", "pond.sunny", Tie.BEST_FRIENDS,
            "Sunny is the loudest bird in town and Peachy the quietest axolotl, and together they're exactly the right volume.",
            listOf(
                Scene(Together.CHAT, "Sunny chirps a whole story. Peachy smiles at every word."),
                Scene(Together.DANCE, "Peachy and Sunny dance on a lily pad. It wobbles. They don't care."),
                Scene(Together.HUG, "Sunny hugs Peachy. Peachy hugs back. Frills wiggle."),
            ),
        ),
        Bond(
            "pond.peachy", "spooky.jelly", Tie.FRIENDS,
            "Two of the smiliest creatures in town, who met when Jelly wobbled into the pond by mistake and Peachy smiled her back out.",
            listOf(
                Scene(Together.HUG, "Peachy and Jelly have a jiggle-hug. Gills wiggle, Jelly wobbles."),
                Scene(Together.CHAT, "Jelly tells Peachy about the Niceness War. Peachy smiles very hard."),
                Scene(Together.DANCE, "Peachy and Jelly wobble-dance on a lily pad."),
            ),
        ),
        Bond(
            "pond.moss", "bits.hop", Tie.FRIENDS,
            "Moss thinks Hop is the coolest frog alive, which makes Hop feel like a true classic and makes Lily furious.",
            listOf(
                Scene(Together.CHAT, "Moss asks Hop how pixels jump. Hop explains for an hour."),
                Scene(Together.TAG, "Hop and Moss play leapfrog. Hop does it in exact squares."),
                Scene(Together.HIGHFIVE, "Moss copies Hop's two-square jump. Boop! High five."),
            ),
        ),

        // Cozy Bears & Arctic Crew
        Bond(
            "bears.bamboo", "bears.honey", Tie.BEST_FRIENDS,
            "Honey found Bamboo chewing her way through the cabin's vegetable patch and invited her in for lunch. They have shared every snack since.",
            listOf(
                Scene(Together.COOK, "Honey and Bamboo make honey cookies. Bamboo eats the dough."),
                Scene(Together.HUG, "Honey hugs Bamboo. Bamboo nibbles Honey's hat a little."),
                Scene(Together.NAP, "Honey and Bamboo nap in the hammock. It holds. Just."),
            ),
        ),
        Bond(
            "bears.snow", "arctic.frost", Tie.FAMILY,
            "Cousins from the far north: Frost has never felt cold and Snow has never felt warm, and Frost always, always lends him his jumper.",
            listOf(
                Scene(Together.HUG, "Frost wraps Snow in a big bear hug. Snow stops shivering."),
                Scene(Together.CHAT, "Frost laughs at Snow's three scarves. Then gives him a fourth."),
                Scene(Together.TAG, "Snow and Frost race across the ice. Snow slips. Frost catches him."),
            ),
        ),
        Bond(
            "arctic.waddle", "arctic.pebble", Tie.FAMILY,
            "Penguin brothers from the same snowy beach. Waddle wants to see everything, Pebble is happy wherever he's sitting, and they have never been apart.",
            listOf(
                Scene(Together.CHAT, "Waddle tells Pebble about a gear he found. Pebble says 'nice'."),
                Scene(Together.NAP, "Pebble naps. Waddle waddles round and round him, on guard."),
                Scene(Together.HUG, "Waddle and Pebble huddle up like they did back home in the snow."),
            ),
        ),
        Bond(
            "arctic.flurry", "foxden.sandy", Tie.FAMILY,
            "Cousins from opposite ends of the world, one from the snow and one from the desert, who swap blankets every Sunday because Pocketville is wrong for both of them.",
            listOf(
                Scene(Together.NAP, "Sandy and Flurry nap in one fox curl. One warm, one cool. Perfect."),
                Scene(Together.CHAT, "Flurry and Sandy swap blankets and stories about home."),
                Scene(Together.HUG, "Sandy hugs Flurry. Too warm. Flurry hugs back anyway."),
            ),
        ),

        // Spooky Cuties, Bit Buddies, Dino Daycare & Fox Den
        Bond(
            "spooky.boo", "spooky.minty", Tie.FRIENDS,
            "Boo is the bravest ghost in the Hollow and Minty the shyest, so Boo floats ahead and checks every room is safe before Minty comes in.",
            listOf(
                Scene(Together.CHAT, "Boo checks the room first. 'All clear, Minty!' Minty peeks in."),
                Scene(Together.HUG, "Minty gets a fright. Boo wraps her up in a ghostly hug."),
                Scene(Together.NAP, "Boo and Minty float side by side at dawn, glowing softly."),
            ),
        ),
        Bond(
            "spooky.boo", "bits.glitch", Tie.FRIENDS,
            "Two ghosts, one fluffy and one pixel, who haunt the clock tower together at night and argue about whether flickering counts as floating.",
            listOf(
                Scene(Together.CHAT, "Boo and Glitch float round the clock tower, arguing about flicker."),
                Scene(Together.HIGHFIVE, "Boo and Glitch try a ghost high five. Their hands go straight through."),
                Scene(Together.TAG, "Glitch and Boo play ghost tag. Glitch teleports. Boo cries foul."),
            ),
        ),
        Bond(
            "spooky.gloop", "spooky.jelly", Tie.FAMILY,
            "Jelly is Gloop's big sister and spends half of every day wiping his slime off other people's things and apologising for him.",
            listOf(
                Scene(Together.HUG, "Jelly hugs Gloop. Now Jelly is also slime."),
                Scene(Together.CHAT, "Jelly tells Gloop to say sorry to Moss. Gloop says it in bubbles."),
                Scene(Together.NAP, "Gloop and Jelly nap in one big wobbly pile."),
            ),
        ),
        Bond(
            "spooky.gloop", "dino.sol", Tie.FRIENDS,
            "Mud Day is Sol's favourite day and Gloop's too, and nobody in town gets as gloriously messy as the two of them together.",
            listOf(
                Scene(Together.TAG, "Gloop and Sol slide through the mud. Sol stomps. Gloop splorps."),
                Scene(Together.HIGHFIVE, "Sol and Gloop high-five. It sticks. They're stuck now."),
                Scene(Together.DANCE, "Gloop and Sol do the mud dance. Everyone else steps back."),
            ),
        ),
        Bond(
            "spooky.minty", "foxden.clover", Tie.BEST_FRIENDS,
            "Two shy friends who hide in the same places and have a secret language made entirely of blinks.",
            listOf(
                Scene(Together.CHAT, "Minty and Clover blink at each other for ten minutes. Big talk."),
                Scene(Together.HUG, "Clover finds Minty hiding. They hide together instead."),
                Scene(Together.NAP, "Minty and Clover nap behind an app icon. Nobody finds them."),
            ),
        ),
        Bond(
            "bits.byte", "bits.hop", Tie.BEST_FRIENDS,
            "Two pixel friends who came out of the same old arcade cabinet. Hop jumps about while Byte naps, and they both think that's perfect.",
            listOf(
                Scene(Together.TAG, "Hop jumps over Byte. Byte pounces. Pixels everywhere."),
                Scene(Together.HIGHFIVE, "Byte and Hop beat a high score together. Pixel high five!"),
                Scene(Together.NAP, "Byte naps. Hop boops quietly beside her."),
            ),
        ),
        Bond(
            "bits.gel", "bits.glitch", Tie.FRIENDS,
            "Glitch never glitches around Gel, and Gel is the only one who has noticed why: he's calm when he's with her.",
            listOf(
                Scene(Together.CHAT, "Glitch talks to Gel for an hour. Not one glitch. Not one."),
                Scene(Together.HUG, "Gel bounces into a hug with Glitch. He flickers, happily."),
                Scene(Together.COOK, "Gel and Glitch bake pixel cupcakes. They taste of nothing. Lovely."),
            ),
        ),
        Bond(
            "dino.rosie", "dino.rex", Tie.FAMILY,
            "Rosie is Rex's big sister and has smoothed over every roar he has ever roared too loudly.",
            listOf(
                Scene(Together.CHAT, "Rosie reminds Rex about his inside roar. He does it. Good job, Rex!"),
                Scene(Together.HUG, "Rex hugs Rosie after a bad day. She lets him roar into her shoulder."),
                Scene(Together.TAG, "Rex and Rosie stomp round the daycare. Rosie stomps carefully."),
            ),
        ),
        Bond(
            "foxden.maple", "foxden.clover", Tie.BEST_FRIENDS,
            "Maple's family found Clover as a tiny bunny under a clover patch, and Maple has had her back every single day since.",
            listOf(
                Scene(Together.HUG, "Maple wraps her tail round Clover like a scarf."),
                Scene(Together.CHAT, "Clover tells Maple about Bao. Maple's tail bristles."),
                Scene(Together.TAG, "Maple and Clover play tag in the woods. Clover always hides best."),
            ),
        ),
        Bond(
            "foxden.ember", "foxden.maple", Tie.FAMILY,
            "Ember is Maple's big sister and the responsible one, which mostly means returning things Maple has 'borrowed'.",
            listOf(
                Scene(Together.CHAT, "Ember tells Maple to put it back. Maple asks 'put what back?'"),
                Scene(Together.TAG, "Ember chases Maple through the woods. Ember wins. Always."),
                Scene(Together.HUG, "Maple gets caught in the rain. Ember wraps her up in her tail."),
            ),
        ),

        // ═════════════ Rivals and real beef ═════════════

        // The great breakfast war: Boba Café vs Bunny Bakery
        Bond(
            "cafe.mocha", "bakery.bao", Tie.BEEF,
            "Mocha told the whole café queue the Bunny Bakery's croissants were 'yesterday's', and Bao answered by baking a very rude bun shaped like a coffee cup. The breakfast war has raged ever since.",
            listOf(
                Scene(Together.SCUFFLE, "Mocha calls Bao's buns stale. Bao throws flour. Dust cloud!"),
                Scene(Together.CHAT, "Bao offers Mocha a bun. She sniffs it suspiciously. The war goes on."),
                Scene(Together.SCUFFLE, "Mocha and Bao argue about breakfast. Coffee and crumbs everywhere."),
            ),
        ),
        Bond(
            "cafe.taro", "bakery.puff", Tie.RIVALS,
            "The friendly front of the breakfast war: Taro and Puff wave at each other across the street every morning, then try to steal each other's queues.",
            listOf(
                Scene(Together.CHAT, "Taro and Puff trade cheeky breakfast insults. Both are smiling."),
                Scene(Together.TAG, "Puff and Taro race to the first customer of the day. It's a tie!"),
                Scene(Together.CHAT, "Taro sticks her tongue out at Puff. Puff sticks hers out back."),
            ),
        ),
        Bond(
            "cafe.mocha", "habesha.selam", Tie.RIVALS,
            "Mocha says her coffee is faster, Selam says faster isn't the point, and the whole town has an opinion. It isn't a fight, just a very long, very polite disagreement.",
            listOf(
                Scene(Together.COFFEE, "Mocha and Selam pour coffee side by side. Each says hers is best."),
                Scene(Together.CHAT, "Mocha asks Selam why buna takes so long. Selam pours her a third cup."),
                Scene(Together.COFFEE, "Selam gives Mocha the baraka round. Mocha secretly loves it."),
            ),
        ),
        Bond(
            "cafe.mocha", "street.snowcap", Tie.BEEF,
            "A letter Snowcap had written home to the mountains slipped out of his scarf at the café, and Mocha read it aloud to the queue before he could stop her. He hasn't set foot in the café since.",
            listOf(
                Scene(Together.CHAT, "Mocha says hello to Snowcap. Snowcap takes the long way round."),
                Scene(Together.SCUFFLE, "Snowcap finally tells Mocha off. Roof snow everywhere!"),
                Scene(Together.CHAT, "Mocha starts to say sorry, then gets distracted. Snowcap walks away."),
            ),
        ),
        Bond(
            "bakery.bao", "foxden.clover", Tie.BEEF,
            "Years ago Bao joked to a crowd that Clover, who lives with the foxes, was 'basically a fox'. He forgot it the next day; she never did, and only lately has he begun to understand why, so it's slowly mending.",
            listOf(
                Scene(Together.CHAT, "Bao offers Clover a bun. She hides behind an icon. He leaves it there."),
                Scene(Together.SCUFFLE, "Bao makes a fox joke. Clover, for once, stands up to him. Dust cloud!"),
                Scene(Together.CHAT, "Bao says sorry to Clover. Badly. But he says it."),
            ),
        ),
        Bond(
            "cafe.fizz", "pond.peachy", Tie.RIVALS,
            "At last summer's Peach Festival, Gran couldn't choose between them and called Peach of the Year a tie, which neither of them can accept, very politely.",
            listOf(
                Scene(Together.CHAT, "Fizz and Peachy compliment each other. Very, very competitively."),
                Scene(Together.DANCE, "Fizz and Peachy have a peachy dance-off. Gran calls it a tie. Again."),
                Scene(Together.CHAT, "Peachy smiles at Fizz. Fizz bubbles at Peachy. Stalemate."),
            ),
        ),
        Bond(
            "bakery.momo", "pond.sunny", Tie.BEEF,
            "Every morning, just as Momo has dozed off on the dough, Sunny chirps right under the bakery window and pops every one of her tiny z's.",
            listOf(
                Scene(Together.SCUFFLE, "Sunny chirps at five. Momo throws a pillow. Feathers and flour!"),
                Scene(Together.CHAT, "Momo asks Sunny to chirp somewhere else. Sunny chirps 'okay!' Loudly."),
                Scene(Together.CHAT, "Sunny brings Momo earmuffs. Momo can't tell if it's a peace offering."),
            ),
        ),
        Bond(
            "bakery.latte", "dino.rex", Tie.BEEF,
            "Whenever anyone plugs in, Rex roars and Latte jumps out of her apron. She never told him it scared her, so he thought she hated him; now he knows, and he's practising a quiet roar.",
            listOf(
                Scene(Together.CHAT, "Rex roars. Latte drops her tray. They both say sorry at once."),
                Scene(Together.CHAT, "Rex tries his quiet roar near Latte. 'rawr.' She almost smiles."),
                Scene(Together.HUG, "Latte gives Rex a tiny cinnamon roll. He's too surprised to roar."),
            ),
        ),

        // The park war: Kickabout FC vs Hoop Squad
        Bond(
            "kickabout.rocket", "hoops.coach", Tie.BEEF,
            "Rocket's shot flew over the fence, bounced through Coach's practice and knocked the whistle out of his mouth, and then Rocket celebrated on the court. Coach has shouted 'Off my court!' every day since.",
            listOf(
                Scene(Together.SCUFFLE, "Rocket's ball lands on the court again. Coach and Rocket: dust cloud!"),
                Scene(Together.CHAT, "Coach tells Rocket to stop celebrating. Rocket celebrates being told."),
                Scene(Together.SCUFFLE, "Coach and Rocket argue about the fence. Nobody wins."),
            ),
        ),
        Bond(
            "kickabout.dribbles", "hoops.swish", Tie.RIVALS,
            "One summer they both showed off for the same crowd and nobody clapped for either of them, so now every trick one does, the other has to beat.",
            listOf(
                Scene(Together.FOOTBALL, "Dribbles juggles twenty times. Swish spins two balls. Neither blinks."),
                Scene(Together.CHAT, "Swish calls Dribbles's rainbow flick 'cute'. Dribbles is outraged."),
                Scene(Together.TAG, "Dribbles and Swish race, both bouncing balls. Both lose them."),
            ),
        ),
        Bond(
            "kickabout.skipper", "hoops.dunk", Tie.RIVALS,
            "Skipper wrote the Park Treaty that splits Saturday mornings between football and hoops, and Dunk keeps 'forgetting' it. Captain against captain, every weekend.",
            listOf(
                Scene(Together.CHAT, "Skipper reads Dunk the Park Treaty. Dunk dunks over it."),
                Scene(Together.FOOTBALL, "Skipper and Dunk play football-basketball. Nobody knows the rules."),
                Scene(Together.SCUFFLE, "Dunk's on the pitch on a Saturday again. Skipper and Dunk: dust cloud!"),
            ),
        ),
        Bond(
            "kickabout.gloves", "foxden.ember", Tie.RIVALS,
            "They both catch every notification in town, and Gloves is somehow always there first. It's the one thing shy Gloves will never, ever let go of.",
            listOf(
                Scene(Together.TAG, "Ember dashes for a message. Gloves is already holding it."),
                Scene(Together.CHAT, "Ember asks Gloves how she got there first. Gloves shrugs. Shyly."),
                Scene(Together.FOOTBALL, "Ember takes penalties at Gloves. Gloves saves every one. Ember fumes."),
            ),
        ),
        Bond(
            "hoops.coach", "pixelstars.streamz", Tie.BEEF,
            "Streamz filmed Coach tripping over a cone, and it became the most-watched video in Pocketville. Coach has banned cameras from the court, and Streamz has banned listening to Coach.",
            listOf(
                Scene(Together.SCUFFLE, "Streamz films Coach. Coach grabs for the camera. Dust cloud!"),
                Scene(Together.CHAT, "Coach tells Streamz to turn it off. She says it's off. It's on."),
                Scene(Together.CHAT, "Streamz asks Coach for a reaction. Coach gives one. Loudly."),
            ),
        ),
        Bond(
            "hoops.coach", "pixeltown.gran", Tie.RIVALS,
            "Gran has beaten Coach at checkers every Thursday for six years, and Coach has demanded a rematch every Thursday for six years.",
            listOf(
                Scene(Together.CHAT, "Gran beats Coach at checkers again. Coach demands a rematch."),
                Scene(Together.CHAT, "Coach accuses Gran of a sneaky double jump. Gran offers him a biscuit."),
                Scene(Together.COFFEE, "Gran and Coach drink tea between games. Neither talks strategy."),
            ),
        ),
        Bond(
            "hoops.dunk", "pixelstars.general", Tie.BEEF,
            "Dunk hangs off the Star Studio's signal tower to practise his grip, and every morning the General finds bar three a little more bent.",
            listOf(
                Scene(Together.SCUFFLE, "The General catches Dunk swinging on bar three. Big dust cloud!"),
                Scene(Together.CHAT, "The General shows Dunk the bent bar. Dunk says it bent by itself."),
                Scene(Together.TAG, "The General chases Dunk round the tower. Dunk's faster. Barely."),
            ),
        ),
        Bond(
            "hoops.alley", "garage.zoom", Tie.RIVALS,
            "There's one fast charger in Clock Square, and every time Alley needs it, Zoom is parked on it, 'just topping up'.",
            listOf(
                Scene(Together.CHAT, "Alley asks Zoom how long he'll be. 'A minute,' he says. It's an hour."),
                Scene(Together.TAG, "Alley and Zoom race to the free charger. Zoom's faster. Alley's smarter."),
                Scene(Together.CHAT, "Alley leaves a note on Zoom: 'Share.' Zoom pretends he can't read."),
            ),
        ),
        Bond(
            "hoops.swish", "arctic.flurry", Tie.BEEF,
            "Swish spins her basketball on top of the app icons where Flurry naps, and it keeps bouncing off Flurry's head. Once it knocked her into the fountain.",
            listOf(
                Scene(Together.CHAT, "Swish's ball bonks Flurry. Again. Flurry curls her tail over her nose."),
                Scene(Together.SCUFFLE, "Flurry finally tells Swish off. Snow and spinning balls everywhere!"),
                Scene(Together.CHAT, "Swish says sorry and spins somewhere else. For a whole day."),
            ),
        ),

        // Who protects Pocketville?
        Bond(
            "court.pudding", "heroes.zap", Tie.BEEF,
            "On the night of the Great Blackout, Pudding carried the first lantern down the clock-tower stairs; Zap flew in afterwards and got the medal. Pudding never said a word, and Zap never asked.",
            listOf(
                Scene(Together.CHAT, "Zap waves at Pudding. Pudding grips his sword a little tighter."),
                Scene(Together.SCUFFLE, "Zap and Pudding rush to the same rescue and collide. Dust cloud!"),
                Scene(Together.CHAT, "Pudding almost tells Zap about the lantern. Almost."),
            ),
        ),
        Bond(
            "heroes.biscuit", "pixelstars.general", Tie.BEEF,
            "Captain Biscuit guards the clock tower by napping on it, and the General writes him up for sleeping on duty every single morning.",
            listOf(
                Scene(Together.CHAT, "The General catches Biscuit napping. Biscuit says it's strategy."),
                Scene(Together.SCUFFLE, "The General and Biscuit argue about naps. Biscuit nods off mid-way."),
                Scene(Together.CHAT, "The General hands Biscuit another write-up. Biscuit files it lovingly."),
            ),
        ),
        Bond(
            "blocks.bolt", "heroes.shadow", Tie.RIVALS,
            "Bolt tried out for the Pocket Heroes on the same day as Shadow, and Shadow got the last cape. Bolt can't let it go, and Shadow can't stop feeling guilty.",
            listOf(
                Scene(Together.TAG, "Bolt and Shadow race to a rescue. Bolt falls apart. Shadow waits."),
                Scene(Together.CHAT, "Shadow tells Bolt that was a great jump. Bolt can't tell if he means it."),
                Scene(Together.HIGHFIVE, "Bolt makes a big save. Shadow high-fives him. Bolt is very confused."),
            ),
        ),
        Bond(
            "heroes.zap", "bits.byte", Tie.RIVALS,
            "Both of them get their energy from the Big Battery, and every time it runs low they blame each other. Boss has scheduled a meeting about it.",
            listOf(
                Scene(Together.CHAT, "Zap and Byte blame each other for the low battery. Again."),
                Scene(Together.SCUFFLE, "Zap and Byte squabble at the Big Battery. Sparks and pixels!"),
                Scene(Together.TAG, "Byte nibbles one percent and runs. Zap chases her across the square."),
            ),
        ),
        Bond(
            "heroes.nova", "garage.beep", Tie.RIVALS,
            "Beep beat Nova by a bumper in the Great Delivery Race with a shortcut through the bakery's back alley, and Nova has demanded a rematch ever since.",
            listOf(
                Scene(Together.TAG, "Nova and Beep race to the same doorstep. Beep honks. Nova blurs."),
                Scene(Together.CHAT, "Nova says the alley shortcut was cheating. Beep says it's a road."),
                Scene(Together.TAG, "Beep and Nova race again. Beep takes a shortcut. Nova groans."),
            ),
        ),

        // Clock tower troubles
        Bond(
            "midnight.sesame", "heroes.shadow", Tie.BEEF,
            "Shadow grew up on the clock tower beside Sesame and left one night to join the Pocket Heroes without saying goodbye. She says she doesn't care, yet she still leaves the top window open, and slowly it's healing.",
            listOf(
                Scene(Together.CHAT, "Shadow says hello to Sesame. She looks straight past him."),
                Scene(Together.SCUFFLE, "Sesame and Shadow argue about that night. It isn't really about that."),
                Scene(Together.CHAT, "Shadow leaves a fish on Sesame's windowsill. It's gone by morning."),
            ),
        ),
        Bond(
            "midnight.sesame", "heroes.biscuit", Tie.RIVALS,
            "Biscuit says the warm spot by the minute hand is his official guard post; Sesame says cats were sleeping there long before heroes were invented.",
            listOf(
                Scene(Together.NAP, "Sesame and Biscuit both nap on the minute hand. Neither will move."),
                Scene(Together.CHAT, "Sesame tells Biscuit that's her spot. Biscuit's already asleep."),
                Scene(Together.SCUFFLE, "Sesame and Biscuit squabble over the warm spot. Fur flies, softly."),
            ),
        ),
        Bond(
            "midnight.ginger", "pixeltown.boss", Tie.BEEF,
            "Ginger sits on every memo Boss writes within three seconds of it touching his desk, and once sat on the only copy of his business plan for an entire meeting.",
            listOf(
                Scene(Together.SCUFFLE, "Boss tries to get his memo back from Ginger. Paper everywhere!"),
                Scene(Together.CHAT, "Boss holds a meeting about Ginger. Ginger attends. On the agenda."),
                Scene(Together.CHAT, "Ginger knocks Boss's pen off the desk. He waits. She does it again."),
            ),
        ),
        Bond(
            "midnight.tofu", "bits.glitch", Tie.BEEF,
            "Glitch drifted through a letter Tofu was carrying from Boss to Gran, and 'I LOVE YOU, MOTHER' arrived as 'I LOVE YOU, MOTHBALL'. Tofu has hissed at him ever since.",
            listOf(
                Scene(Together.SCUFFLE, "Glitch floats too near Tofu's mail. Hissing and pixels everywhere!"),
                Scene(Together.CHAT, "Glitch tries to say sorry to Tofu. It comes out 'ssss-sofa'."),
                Scene(Together.CHAT, "Tofu guards the mail as Glitch passes. He flickers away, sadly."),
            ),
        ),
        Bond(
            "court.lumi", "street.timber", Tie.BEEF,
            "Lumi frosts the clock face every morning; Timber dozes against it by his fire and warms it right back up. The clock is either icy or toasty, never both.",
            listOf(
                Scene(Together.SCUFFLE, "Lumi frosts the clock. Timber warms it. Frost and smoke everywhere!"),
                Scene(Together.CHAT, "Lumi asks Timber to move. Timber is asleep. Crackling."),
                Scene(Together.CHAT, "Timber says a clock can be cozy. Lumi says a clock should be correct."),
            ),
        ),
        Bond(
            "court.lumi", "cafe.matcha", Tie.BEEF,
            "Matcha arrived forty minutes late to Lumi's birthday party because she stopped to watch a snail cross the road, and by then the ice swan had melted into a puddle.",
            listOf(
                Scene(Together.CHAT, "Lumi tells Matcha she's late. Matcha says time is a feeling."),
                Scene(Together.SCUFFLE, "Lumi and Matcha argue about being on time. Frost and steam everywhere!"),
                Scene(Together.COFFEE, "Matcha brings Lumi a tea, ten minutes late. Lumi almost smiles."),
            ),
        ),
        Bond(
            "arctic.waddle", "foxden.sandy", Tie.BEEF,
            "Sandy naps on the sunniest stone of the clock tower, and Waddle waddles along the ledge and steps on her tail about once an hour, always by accident.",
            listOf(
                Scene(Together.CHAT, "Waddle steps on Sandy's tail. 'Sorry!' Again. Hour three."),
                Scene(Together.SCUFFLE, "Sandy finally snaps at Waddle. Fur and feathers everywhere!"),
                Scene(Together.CHAT, "Waddle paints Sandy a 'Tail Zone' sign. She almost forgives him."),
            ),
        ),
        Bond(
            "habesha.yonas", "bakery.momo", Tie.RIVALS,
            "They have tied the town Nap-Off three years running, because the judges keep falling asleep before either of them wakes up.",
            listOf(
                Scene(Together.NAP, "Yonas and Momo nap side by side for the Nap-Off. The judges nap too."),
                Scene(Together.CHAT, "Momo says she won. Yonas says he won. Both yawn mid-argument."),
                Scene(Together.NAP, "Yonas and Momo try to out-nap each other on the clock. A draw."),
            ),
        ),

        // The Big Battery
        Bond(
            "midnight.mochi", "bears.bamboo", Tie.BEEF,
            "Mochi is convinced Bamboo is secretly eating the Big Battery's charge, because whenever Bamboo hangs off it, the glow drops. She has drawn diagrams.",
            listOf(
                Scene(Together.SCUFFLE, "Mochi accuses Bamboo of eating the battery. Bamboo is chewing. Dust!"),
                Scene(Together.CHAT, "Mochi shows Bamboo her diagrams. Bamboo eats one."),
                Scene(Together.CHAT, "Bamboo opens her mouth to prove it's empty. Mochi checks. Thoroughly."),
            ),
        ),
        Bond(
            "midnight.mochi", "arctic.pebble", Tie.RIVALS,
            "They hang off the Big Battery side by side: Mochi panics at fifteen percent, Pebble wouldn't panic at zero, and each thinks the other is doing it wrong.",
            listOf(
                Scene(Together.CHAT, "Mochi screams 'fifteen percent!' Pebble says 'it's fine.'"),
                Scene(Together.CHAT, "Pebble tells Mochi to breathe. Mochi breathes very, very fast."),
                Scene(Together.NAP, "Mochi finally falls asleep on Pebble. Pebble says 'see?'"),
            ),
        ),
        Bond(
            "cafe.taro", "pond.lily", Tie.RIVALS,
            "They share the Hang-On record at the Big Battery, forty-one minutes each, and every week one of them tries to break the tie.",
            listOf(
                Scene(Together.CHAT, "Taro and Lily hang off the Big Battery. Neither lets go. Hour two."),
                Scene(Together.TAG, "Taro and Lily race up the Big Battery. Lily sticks. Taro slips."),
                Scene(Together.HIGHFIVE, "Taro and Lily let go at the exact same time. Grudging high five."),
            ),
        ),
        Bond(
            "garage.bubbles", "bears.bamboo", Tie.BEEF,
            "Last summer Bamboo nibbled the daisy on Bubbles's roof right down to the stalk, thinking it was a snack. Bubbles has never been so awake in her life.",
            listOf(
                Scene(Together.SCUFFLE, "Bubbles wakes to find Bamboo sniffing her daisy. Bubbles everywhere!"),
                Scene(Together.CHAT, "Bamboo says sorry to Bubbles. Mid-chew. It does not help."),
                Scene(Together.CHAT, "Bamboo brings Bubbles a new daisy. She's eaten half of it."),
            ),
        ),

        // Builders, cooks and performers
        Bond(
            "blocks.brick", "dino.sol", Tie.BEEF,
            "Sol has stomped through, climbed up or sat on eleven of Brick's half-built towers this year alone, and Brick keeps a chart.",
            listOf(
                Scene(Together.SCUFFLE, "Sol knocks down Brick's tower. Brick chases him. Brick dust everywhere!"),
                Scene(Together.CHAT, "Brick adds another line to the Sol chart. Sol says sorry. Again."),
                Scene(Together.CHAT, "Sol asks Brick if he can help build. Brick says 'Absolutely not.'"),
            ),
        ),
        Bond(
            "blocks.waffle", "pixeltown.sizzle", Tie.RIVALS,
            "Every spring Waffle and Sizzle meet in the Pancake Cup final in Clock Square, and every spring at least one pancake ends up stuck to the clock face.",
            listOf(
                Scene(Together.COOK, "Waffle and Sizzle have a flip-off. A pancake lands on the clock."),
                Scene(Together.CHAT, "Sizzle calls Waffle's pancakes 'fluffy'. Waffle takes it as an insult."),
                Scene(Together.COOK, "Waffle and Sizzle cook side by side. Neither admits the other is good."),
            ),
        ),
        Bond(
            "arctic.frost", "pixeltown.sizzle", Tie.RIVALS,
            "At the Winter Market every year they argue about whether food should be hot or cold, ever since Sizzle melted one of Frost's snow-wrapped parcels with a pancake.",
            listOf(
                Scene(Together.COOK, "Frost and Sizzle cook side by side. One sizzles, one freezes."),
                Scene(Together.CHAT, "Sizzle says food should be hot. Frost says ice cream exists."),
                Scene(Together.CHAT, "Frost blows on Sizzle's pancake to cool it. Sizzle is offended."),
            ),
        ),
        Bond(
            "blocks.beats", "pixelstars.diva", Tie.RIVALS,
            "At the Winter Show, Beats dropped a bass line under Diva's slow ballad without asking. Diva is still cross, though she has been caught humming it.",
            listOf(
                Scene(Together.CHAT, "Diva tells Beats her ballads need no bass. Beats taps a bass line."),
                Scene(Together.DANCE, "Beats drops a beat under Diva's song. The crowd dances. Diva fumes."),
                Scene(Together.CHAT, "Diva hums Beats's bass line, then stops herself. Beats grins."),
            ),
        ),
        Bond(
            "pixelstars.flex", "habesha.abel", Tie.BEEF,
            "Flex put Abel's eskista shoulder move in his music video, called it the 'Flex Shrug' and never once said where it came from.",
            listOf(
                Scene(Together.DANCE, "Abel and Flex have a dance-off. Abel's shoulders win by a mile."),
                Scene(Together.SCUFFLE, "Abel tells Flex it's eskista, not a shrug. They squabble. Shoulders fly!"),
                Scene(Together.CHAT, "Flex almost says sorry to Abel. Says 'nice weather' instead."),
            ),
        ),
        Bond(
            "pixelstars.streamz", "spooky.minty", Tie.BEEF,
            "Streamz filmed Minty behind a tree and posted it as a 'REAL GHOST SIGHTING'. Now strangers come to the Hollow to stare, and Minty has stopped singing, even in the bath.",
            listOf(
                Scene(Together.CHAT, "Streamz waves her camera. Minty disappears completely."),
                Scene(Together.SCUFFLE, "Minty finally says 'Stop filming me!' Ghostly dust everywhere!"),
                Scene(Together.CHAT, "Streamz deletes the ghost video. Minty peeks out. Just a bit."),
            ),
        ),

        // Gardens, maps and puddles
        Bond(
            "habesha.liya", "court.rosa", Tie.RIVALS,
            "At the Spring Fair the judges couldn't choose between Rosa's rose and Liya's Adey Abeba and gave them both a 'very good' ribbon, which satisfied neither.",
            listOf(
                Scene(Together.CHAT, "Rosa says roses are the queen of flowers. Liya asks 'why?' Six times."),
                Scene(Together.TAG, "Liya and Rosa race to plant the first spring flowers. A tie, again."),
                Scene(Together.CHAT, "Liya and Rosa both bring flowers to Gran. Gran needs a bigger vase."),
            ),
        ),
        Bond(
            "court.rosa", "dino.rosie", Tie.RIVALS,
            "Rosa wants to plant the tulip bed by the castle wall and Rosie wants to guard it, and after a year of arguing neither has noticed they want the same thing.",
            listOf(
                Scene(Together.CHAT, "Rosa wants to plant the tulips. Rosie says they're guarded."),
                Scene(Together.TAG, "Rosie chases Rosa off the tulip bed. Rosa plants one as she runs."),
                Scene(Together.CHAT, "Rosa and Rosie both water the tulips. Separately. At the same time."),
            ),
        ),
        Bond(
            "garage.rumble", "street.mossy", Tie.BEEF,
            "Rumble drove through Mossy's prize vegetable bed on his way to 'the most interesting puddle in town', and his apology was mostly about the puddle.",
            listOf(
                Scene(Together.CHAT, "Rumble says sorry to Mossy. Then says 'but the puddle!' again."),
                Scene(Together.SCUFFLE, "Rumble rolls too close to Mossy's gate. Leaves and mud fly!"),
                Scene(Together.CHAT, "Mossy tells Rumble the gate is closed. To him. Forever. Probably."),
            ),
        ),
        Bond(
            "garage.rumble", "arctic.waddle", Tie.RIVALS,
            "They're racing to draw the first complete map of Pocketville, and neither will share notes, even though they keep ending up in the same corners.",
            listOf(
                Scene(Together.TAG, "Rumble and Waddle race to the far corner of town. Rumble gets stuck."),
                Scene(Together.CHAT, "Waddle says that corner's on his map. Rumble says his map's bigger."),
                Scene(Together.CHAT, "Rumble and Waddle compare maps by accident. They're both wrong."),
            ),
        ),
        Bond(
            "garage.zoom", "foxden.ember", Tie.RIVALS,
            "They race down Main Street to the bakery every morning. Ember usually wins, and Zoom always says it doesn't count because she cut through a garden.",
            listOf(
                Scene(Together.TAG, "Zoom and Ember race to the bakery. Ember wins. Zoom protests."),
                Scene(Together.CHAT, "Zoom says gardens aren't roads. Ember says roads are slow."),
                Scene(Together.TAG, "Ember and Zoom race to the square. A pigeon wins."),
            ),
        ),
        Bond(
            "street.cottie", "foxden.maple", Tie.RIVALS,
            "Two years ago Maple swapped Cottie's doormat for one that said 'GO AWAY', and their prank war has been escalating ever since. Neither would miss it for the world.",
            listOf(
                Scene(Together.CHAT, "Cottie hides glitter in Maple's tail. Maple swears revenge."),
                Scene(Together.TAG, "Maple swaps Cottie's door knocker. Cottie chases her down the street."),
                Scene(Together.HIGHFIVE, "Cottie and Maple prank Boss together. Truce, for one hour."),
            ),
        ),
        Bond(
            "bears.honey", "foxden.maple", Tie.BEEF,
            "For three summers a honey pot has vanished from Honey's windowsill, with little fox paw-prints in the flowerbed every time. Honey still leaves it out every July.",
            listOf(
                Scene(Together.SCUFFLE, "Honey catches Maple by the windowsill. Honey and fur fly!"),
                Scene(Together.CHAT, "Honey asks Maple where the pot went. Maple licks her lips."),
                Scene(Together.CHAT, "Honey leaves the pot out again. Maple takes it. Both smile, secretly."),
            ),
        ),
        Bond(
            "midnight.ginger", "bears.snow", Tie.BEEF,
            "Snow's favourite warm spot by the cabin stove is stolen by Ginger every time he gets up, and Snow is far too shy to ask for it back.",
            listOf(
                Scene(Together.CHAT, "Snow gets up for one second. Ginger is in his spot."),
                Scene(Together.SCUFFLE, "Snow finally asks Ginger to move. A furry squabble by the stove!"),
                Scene(Together.NAP, "Ginger and Snow end up sharing the warm spot. Neither admits it."),
            ),
        ),
        Bond(
            "bakery.puff", "dino.pip", Tie.RIVALS,
            "The top swing on the Wi-Fi mast is Puff's favourite spot in town; Pip says the Wi-Fi is best up there and climbs onto it every afternoon.",
            listOf(
                Scene(Together.CHAT, "Puff tells Pip it's her swing. Pip says it's for science."),
                Scene(Together.TAG, "Puff and Pip race up Observatory Hill. Pip climbs faster."),
                Scene(Together.CHAT, "Pip and Puff share the swing. The signal drops. Both get dizzy."),
            ),
        ),

        // Night owls, frogs, dinos and blobs
        Bond(
            "pixeltown.astro", "spooky.boo", Tie.RIVALS,
            "Astro says the dark round shape at the top of the sky is a black hole; Boo says it's the most beautiful full moon there ever was. They've argued every clear night for two years, sharing one telescope.",
            listOf(
                Scene(Together.CHAT, "Astro and Boo argue: black hole or moon? One telescope, two answers."),
                Scene(Together.COFFEE, "Boo brings cocoa to the observatory. They argue more warmly."),
                Scene(Together.CHAT, "Boo says it glows. Astro writes 'Fascinating'. Grudgingly."),
            ),
        ),
        Bond(
            "bears.cocoa", "spooky.boo", Tie.BEEF,
            "Cocoa hibernates from eleven o'clock sharp, and every night at five past eleven Boo knocks on his window to show him the moon.",
            listOf(
                Scene(Together.CHAT, "Boo knocks at five past eleven. Cocoa pulls the blanket over his head."),
                Scene(Together.SCUFFLE, "Cocoa finally opens the window. A very sleepy pillow fight!"),
                Scene(Together.CHAT, "Boo shows Cocoa the moon. Cocoa says 'Oh.' Then goes back to bed."),
            ),
        ),
        Bond(
            "pond.lily", "bits.hop", Tie.RIVALS,
            "Hop says pixel frogs jump better than real ones. Lily took it as an insult to frogs everywhere, and they've had a jumping contest every Saturday for six months.",
            listOf(
                Scene(Together.TAG, "Lily and Hop have a jumping contest. Hop jumps in exact squares."),
                Scene(Together.CHAT, "Lily says real frogs don't flicker. Hop says real frogs can't boop."),
                Scene(Together.HIGHFIVE, "Lily and Hop tie again. A sticky-pixel high five."),
            ),
        ),
        Bond(
            "pond.moss", "spooky.gloop", Tie.BEEF,
            "Moss and Gloop both use the low road along the bottom of town, and Gloop leaves it so sticky that Moss's hops turn into shloops.",
            listOf(
                Scene(Together.SCUFFLE, "Moss gets stuck in Gloop's trail. Slime and splashes everywhere!"),
                Scene(Together.CHAT, "Gloop says his trail is sparkly. Moss says it's sticky. Both true."),
                Scene(Together.CHAT, "Moss shouts 'Gloop!' Gloop is secretly pleased he noticed."),
            ),
        ),
        Bond(
            "court.sprout", "dino.rex", Tie.RIVALS,
            "Rex says a dragon who blows bubbles isn't a real dino, mostly because he's jealous of how much everyone loves Sprout's bubbles.",
            listOf(
                Scene(Together.CHAT, "Rex roars at Sprout. Sprout bubbles back. Rex says it doesn't count."),
                Scene(Together.TAG, "Sprout and Rex race round the daycare. Sprout's bubbles trip Rex."),
                Scene(Together.SCUFFLE, "Rex and Sprout have a roar-off. Bubbles and noise everywhere!"),
            ),
        ),
        Bond(
            "spooky.jelly", "bits.gel", Tie.RIVALS,
            "Two of the nicest blobs in Pocketville, locked in the Great Niceness War: every gift, hug and thank-you note has to be bigger than the last one.",
            listOf(
                Scene(Together.HUG, "Jelly hugs Gel. Gel hugs back harder. Jelly hugs harder still."),
                Scene(Together.CHAT, "Gel gives Jelly a card. Jelly gives Gel a bigger card."),
                Scene(Together.CHAT, "Jelly and Gel both say 'you first' at the door. For ten minutes."),
            ),
        ),
    ) + AnimalBible.bonds + WorkBible.bonds
}

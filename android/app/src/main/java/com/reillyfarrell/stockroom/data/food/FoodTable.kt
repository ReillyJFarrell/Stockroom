package com.reillyfarrell.stockroom.data.food

/**
 * How long unopened or fresh food usually keeps its quality: names, then room
 * temperature, fridge and freezer. The first name is the one people see.
 * d, w, m and y are days, weeks, months and years. A dash means there's no
 * sensible answer, such as eggs in the freezer.
 *
 * The times are the short end of the ranges in the USDA's FoodKeeper data.
 * It has no number for the rows marked *, usually because it says to follow
 * the package or wait until ripe, so those are common rules of thumb.
 */
internal val foodTable = """
    # Dairy and eggs
    butter | - | 1m | 6m
    buttermilk | - | 1w | 3m
    cheese, cheddar, swiss cheese, gouda, parmesan | - | 1m | 3m
    soft cheese, brie, camembert, goat cheese, feta, fresh mozzarella | - | 1w | 6m
    sliced cheese, cheese slice, american cheese | - | 3w | -
    string cheese | - | 5m | -
    cottage cheese, ricotta | - | 2w | -
    cream cheese | - | 2w | -
    cream, heavy cream, whipping cream | - | 10d | 3m
    half and half | - | 3d | 4m
    whipped cream | - | 3w | -
    coffee creamer, creamer | - | 3w | -
    sour cream * | - | 2w | -
    eggs | - | 3w | -
    egg white, liquid egg, egg substitute | - | 7d | -
    eggnog | - | 3d | 6m
    kefir | - | 1w | -
    margarine | - | 6m | 12m
    milk, whole milk, skim milk, chocolate milk, lactose free milk * | - | 7d | 3m
    plant milk, almond milk, oat milk, oat drink, soy milk, soy drink, almond drink, rice milk, plant based milk alternative * | - | 7d | -
    evaporated milk, condensed milk | 12m | - | -
    powdered milk, milk powder | 3y | - | -
    pudding * | - | 1w | -
    yogurt, yoghurt, greek yogurt, skyr | - | 1w | 1m

    # Meat, poultry and fish
    beef, steak, beef roast, brisket | - | 3d | 4m
    ground beef, minced beef, ground pork, ground lamb, hamburger, burger | - | 1d | 3m
    lamb, veal, venison, bison | - | 3d | 4m
    pork, pork chop, pork loin, pork rib, pork shoulder | - | 3d | 4m
    chicken, chicken breast, chicken thigh, chicken leg, chicken wing, poultry | - | 1d | 9m
    turkey, turkey breast | - | 1d | 9m
    ground turkey, ground chicken | - | 1d | 3m
    rotisserie chicken | - | 3d | 4m
    chicken nugget, chicken tender | - | 3d | 1m
    bacon | - | 1w | 1m
    turkey bacon | - | 2w | 2m
    ham | - | 3d | 1m
    hot dog, hotdog, frankfurter | - | 2w | 1m
    sausage, bratwurst, chorizo | - | 1d | 1m
    smoked sausage, kielbasa | - | 1w | 1m
    pepperoni, salami | - | 2w | 1m
    lunch meat, deli meat, sliced turkey, sliced ham, cold cut | - | 3d | 1m
    prosciutto | - | 2m | 1m
    jerky, beef jerky | 12m | - | -
    fish, cod, tilapia, halibut, haddock, trout | - | 1d | 4m
    salmon, catfish, mackerel | - | 1d | 2m
    smoked salmon, smoked fish | - | 14d | 6m
    tuna | 18m | 1d | 2m
    sardine, anchovy | 1y | - | -
    shrimp, prawn, scallop, squid | - | 1d | 6m
    crab, clam, mussel, oyster, lobster | - | 1d | 2m
    tofu | - | 1w | 5m

    # Fruit
    apples | 3w | 4w | 8m
    apricots * | 2d | 2d | -
    avocados * | 3d | 3d | -
    bananas * | 4d | 3d | 2m
    blackberries, berry | - | 3d | 12m
    blueberries | - | 1w | 8m
    strawberries, raspberries | - | 2d | 8m
    cherries | - | 2d | 8m
    cranberries | - | 2m | 12m
    oranges, lemon, lime, grapefruit, tangerine, clementine, mandarin, citrus | 10d | 10d | -
    grapes | 1d | 1w | 1m
    kiwi, kiwifruit, kiwi fruit * | 3d | 3d | -
    mangoes, papaya | 3d | 1w | 6m
    melon, honeydew | 2d | 3d | 1m
    cantaloupe | 2d | 5d | 12m
    watermelon | 1d | 3d | 12m
    peaches, nectarine, plum, pear * | 3d | 3d | 2m
    pineapple * | 3d | 5d | 10m
    pomegranates | 2d | 1m | 10m
    dates | 2m | 12m | 1y

    # Vegetables and herbs
    artichokes | 1d | 1w | -
    asparagus | - | 3d | 5m
    green beans, snap pea, snow pea | - | 3d | 8m
    beets, beetroot | 1d | 1w | 6m
    bok choy | - | 2d | 10m
    broccoli, cauliflower, brussels sprout | - | 3d | 10m
    cabbage | - | 1w | 10m
    carrots, parsnip | - | 2w | 10m
    celery | - | 1w | 10m
    corn, sweetcorn, corn on the cob | - | 1d | 8m
    cucumbers | - | 4d | -
    eggplant, aubergine | 1d | 4d | 6m
    garlic | 1m | 3d | 1m
    ginger, ginger root | 2d | 2w | 6m
    kale | - | 3d | 8m
    leeks | - | 1w | 10m
    lettuce, romaine, iceberg | - | 1w | -
    spinach, salad, salad green, salad mix, bagged salad, arugula, spring mix | - | 3d | -
    mushrooms | - | 3d | 10m
    onions | 1m | 2m | 10m
    green onions, spring onion, scallion | - | 1w | 10m
    peppers, bell pepper, jalapeno, hot pepper | - | 4d | 6m
    potatoes | 1m | 1w | 10m
    sweet potatoes, yam | 2w | - | -
    pumpkin | 2m | 3m | -
    radishes | - | 10d | -
    zucchini, courgette, summer squash | 1d | 4d | 10m
    winter squash, butternut squash, acorn squash, spaghetti squash, squash | 2w | 1m | 10m
    tomatoes, cherry tomato * | 5d | 5d | 2m
    turnips | - | 2w | 8m
    cilantro, mint, rosemary, thyme, chive, fresh oregano | 1w | 2w | -
    basil, fresh basil | 5d | 10d | -
    parsley, fresh parsley | - | 2d | 3m
    kimchi, sauerkraut | - | 6m | -

    # Bread and baked goods
    bread, sliced bread, white bread, whole wheat bread, bun, roll, pita, naan, loaf | 14d | - | 3m
    bagels | 1d | - | 3m
    tortillas, flour tortilla | 3m | - | 6m
    corn tortillas | 25d | 60d | -
    cake, muffin, cupcake | 3d | - | 6m
    cheesecake | - | 3d | 3m
    cookies, biscuit | 2m | - | 8m
    donuts, doughnut | 1d | - | -
    pastries, danish, croissant | 5d | - | -
    pie, apple pie, fruit pie | 1d | - | 8m
    croutons | 5m | - | 11m
    breadcrumbs, bread crumb | 6m | - | -
    dough, cookie dough, pizza dough * | - | 3d | 2m

    # Prepared food
    leftovers | - | 3d | 2m
    soup, stew | 2y | 3d | 2m
    pizza, frozen pizza | - | 3d | 12m
    casserole, quiche, lasagna, lasagne | - | 3d | 2m
    burritos | - | 3d | 2m
    frozen meal, frozen dinner, ready meal, tv dinner | - | 3d | 12m
    potato salad, pasta salad, coleslaw, egg salad, chicken salad, tuna salad | - | 3d | -
    guacamole | - | 3d | 3m
    hummus | - | 7d | -
    dip | - | 2w | -
    french fries, frozen fries, tater tot, hash brown | - | - | 12m
    waffles, frozen waffle, frozen pancake | - | - | 3m
    frozen vegetables, frozen vegetable mix, frozen pea, frozen corn | - | 3d | 10m
    frozen fruit, frozen berry | - | - | 10m
    ice cream, gelato, frozen yogurt | - | - | 6m
    popsicles, ice pop, sorbet, sherbet | - | - | 9m

    # Cans and jars
    canned food, canned vegetable, canned meat, canned bean, canned soup, baked bean, refried bean, spam | 2y | - | -
    canned fruit, canned tomato, fruit cocktail | 12m | - | -
    canned fish, canned tuna, tinned fish | 1y | - | -
    tomato paste | 27m | - | -
    applesauce, apple sauce | 12m | - | -
    pasta sauce, spaghetti sauce, tomato sauce, marinara, marinara sauce | 18m | - | -
    salsa | 1y | 4d | -
    pesto | - | 6m | 1m
    olives | 12m | 2w | -
    pickles | 1y | - | -
    jam, jelly, preserve, marmalade | 6m | - | -
    honey, bee honey | 2y | - | -
    peanut butter | 6m | - | -
    almond butter | 1y | - | -
    cashew butter | 3m | - | -
    chocolate spread, hazelnut spread, cocoa and hazelnut spread * | 12m | - | -
    tahini | 1y | - | -
    broth, stock, bouillon * | 12m | 7d | 2m
    coconut milk, coconut cream | 2y | - | -

    # Condiments
    ketchup, cocktail sauce, chili sauce | 1y | - | -
    mustard | 1y | - | -
    mayonnaise, mayo | 3m | - | -
    barbecue sauce, bbq sauce | 1y | - | -
    hot sauce | 6m | - | -
    soy sauce, teriyaki sauce | 3y | - | -
    worcestershire sauce, marinade | 1y | - | -
    oyster sauce, hoisin sauce | 18m | - | -
    salad dressing, ranch dressing, ranch, vinaigrette | 6m | - | -
    horseradish | - | 12m | -
    gravy | 2y | 3d | -
    vinegar | 2y | - | -
    syrup, maple syrup, pancake syrup | 1y | - | -
    chocolate syrup, chocolate sauce | 2y | - | -

    # Dry goods and baking
    rice, white rice, jasmine rice, basmati rice | 2y | - | -
    brown rice | 1y | - | -
    pasta, spaghetti, macaroni, penne, noodle, egg noodle | 2y | - | -
    fresh pasta, ravioli, tortellini | - | 1d | 2m
    mac and cheese, macaroni and cheese * | 12m | 3d | -
    dried beans, bean, black bean, kidney bean, pinto bean, chickpea | 1y | - | -
    lentils, split pea | 1y | - | -
    quinoa | 2y | - | -
    oats, oatmeal, rolled oat, porridge | 12m | - | -
    cereal, breakfast cereal, corn flake | 6m | - | -
    granola, muesli | 6m | - | -
    granola bars, cereal bar, protein bar | 6m | - | -
    grits, polenta | 12m | - | -
    flour, white flour, all purpose flour | 6m | - | -
    whole wheat flour | 3m | 6m | -
    cornmeal | 6m | - | -
    cornstarch | 18m | - | -
    baking powder | 6m | - | -
    baking soda | 2y | - | -
    yeast | 2y | - | 6m
    cake mix, brownie mix, bread mix | 12m | - | -
    pancake mix | 9m | - | -
    frosting, icing | 10m | - | -
    pudding mix, soup mix | 1y | - | -
    gelatin, jello | 10m | - | -
    olive oil, vegetable oil, cooking oil, sesame oil | 6m | - | -
    canola oil, sunflower oil, avocado oil | 1y | - | -
    coconut oil | 3y | - | -
    cooking spray | 2y | - | -
    shortening | 1y | - | -
    spices, spice, seasoning, black pepper, ground pepper, cinnamon, cumin, paprika, chili powder, garlic powder, onion powder | 1y | - | -
    dried herbs, dried oregano, dried basil, oregano, bay leaf | 1y | - | -
    vanilla extract | 2y | - | -

    # Snacks and sweets
    crackers, graham cracker | 6m | - | 3m
    chips, potato chip, tortilla chip, crisp | 2m | - | -
    pretzels | 4m | - | -
    popcorn, microwave popcorn | 6m | - | -
    nuts, mixed nut | 1y | - | 6m
    almonds, peanut | 4w | 8m | 10m
    cashews, pecan, walnut, pistachio, macadamia | 2w | 6m | 12m
    raisins, dried fruit, dried cranberry, dried apricot, dried mango | 6m | - | -
    fruit snacks, gummy | 6m | - | -
    chocolate, dark chocolate, milk chocolate, chocolate bar, chocolate chip | 1y | - | -
    marshmallows | 1y | - | -
    toaster pastries | 6m | - | -

    # Drinks
    coffee, coffee bean, ground coffee | 3m | - | 6m
    instant coffee | 1y | - | -
    tea, tea bag, green tea, black tea | 18m | - | -
    hot chocolate, cocoa powder, hot cocoa * | 2y | - | -
    juice, fruit juice, apple juice, orange juice * | 3w | 7d | 8m
    lemon juice, lime juice | 12m | - | -
    soda, soft drink, cola, root beer, ginger ale, dr pepper * | 6m | - | -
    coconut water | 12m | - | -
    wine, red wine, white wine | 1y | - | -
""".trimIndent()

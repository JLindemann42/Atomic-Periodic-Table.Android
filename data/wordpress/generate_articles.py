"""Writes atomic-articles.xml, a WordPress import file (WXR), from the articles below.

Import it under Tools > Import > WordPress. The posts arrive as drafts tagged `article`, written as
normal editor blocks. Run this again after changing an article:

    python data/wordpress/generate_articles.py
"""
import os
from xml.sax.saxutils import escape

AUTHOR_LOGIN = "j-lindemann"
AUTHOR_NAME = "Jonatan Lindemann"
SITE = "https://jlindemann.se/homepage"
CREATED = "2026-11-02 09:00:00"
FIRST_POST_ID = 90101


def p(text):
    return f'<!-- wp:paragraph -->\n<p>{text}</p>\n<!-- /wp:paragraph -->'


def h2(text):
    return f'<!-- wp:heading -->\n<h2 class="wp-block-heading">{text}</h2>\n<!-- /wp:heading -->'


def ul(*items):
    rows = "\n".join(f'<!-- wp:list-item -->\n<li>{item}</li>\n<!-- /wp:list-item -->' for item in items)
    return f'<!-- wp:list -->\n<ul class="wp-block-list">{rows}</ul>\n<!-- /wp:list -->'


def table(header, *rows):
    head = "".join(f"<th>{cell}</th>" for cell in header)
    body = "".join("<tr>" + "".join(f"<td>{cell}</td>" for cell in row) + "</tr>" for row in rows)
    return (
        '<!-- wp:table -->\n<figure class="wp-block-table"><table>'
        f"<thead><tr>{head}</tr></thead><tbody>{body}</tbody>"
        "</table></figure>\n<!-- /wp:table -->"
    )


ARTICLES = [
    {
        "title": "Why gold doesn't tarnish",
        "slug": "why-gold-doesnt-tarnish",
        "excerpt": "Silver darkens and iron rusts, but gold looks the same after thousands of years. The reason lies in its electrons, and in Einstein's relativity.",
        "blocks": [
            p("Leave a silver spoon out for a few months and it turns dark. Leave iron out in the rain and it rusts. Gold pulled from a tomb after thousands of years still shines as if it had just been polished. Gold is unusual among metals, and the reason lies in how its electrons behave."),
            h2("What tarnish is"),
            p("Tarnish is a chemical reaction on the surface of a metal. Silver reacts with traces of sulfur compounds in the air and forms a thin film of black silver sulfide. Copper slowly forms the green patina you see on old roofs and statues. Iron reacts with oxygen and water to form rust, which flakes off and exposes fresh metal underneath."),
            p("For any of this to happen, the metal has to bond with something from its surroundings, and gold is very reluctant to do that."),
            h2("The bond that won't form"),
            p("For oxygen to react with a metal, an oxygen molecule first has to stick to the surface and split in two. On most metals this happens easily, because the metal's electrons can form bonds with the oxygen."),
            p("On gold, the same electrons do more harm than good. Its filled 5d electrons sit at an energy where they repel the oxygen more than they attract it. In 1995, the researchers Bjørk Hammer and Jens Nørskov calculated this directly, and found that gold is the only metal where the reaction is unfavourable at every step."),
            h2("Where relativity comes in"),
            p("Gold has 79 protons, and their pull is so strong that its innermost electrons move at more than half the speed of light. At that speed, the effects of special relativity become large enough to matter for chemistry. The 6s orbital shrinks and binds its electron unusually tightly, while the 5d orbitals shift in energy."),
            p("The same effect gives gold its colour. Most metals reflect all visible light about equally and look silvery. In gold, the energy gap between the 5d and 6s levels has narrowed enough to absorb blue light, so what reflects back to your eye looks yellow."),
            h2("Not completely untouchable"),
            p("Gold's resistance has limits:"),
            ul(
                "<strong>Aqua regia</strong>, a mixture of nitric and hydrochloric acid, dissolves it. The nitric acid oxidises a little of the gold, and chloride ions immediately lock the resulting gold ions away, so the reaction keeps going.",
                "<strong>Gold nanoparticles</strong> are surprisingly reactive. In the 1980s, Masatake Haruta showed that tiny particles of gold can catalyse reactions even below room temperature, which bulk gold cannot do.",
            ),
            p("So gold isn't chemically dead. A piece large enough to wear or to hold simply has nothing in the air that it wants to react with."),
        ],
    },
    {
        "title": "Why mercury is a liquid",
        "slug": "why-mercury-is-a-liquid",
        "excerpt": "Mercury is the only metal that stays liquid at room temperature, even though the metals around it melt at hundreds of degrees. Here is what makes it different.",
        "blocks": [
            p("Only two elements are liquid at standard room temperature: bromine and mercury. Bromine is a nonmetal made of loosely attracted molecules, so that makes some sense. Mercury is a metal, and it sits in the periodic table right next to gold, which melts at over a thousand degrees."),
            h2("A strange place in the table"),
            p("Mercury is in group 12, below zinc and cadmium. Going down a group, you might expect a steady trend, but mercury breaks it sharply:"),
            table(
                ["Metal", "Melting point"],
                ["Zinc", "420 °C"],
                ["Cadmium", "321 °C"],
                ["Mercury", "−39 °C"],
                ["Gold, its neighbour", "1064 °C"],
                ["Thallium, its other neighbour", "304 °C"],
            ),
            h2("Metals hold together by sharing"),
            p("Atoms in a metal are bonded by sharing their outer electrons across the whole piece of metal. The more readily an atom shares, the stronger the bonding tends to be, and the higher the melting point."),
            p("Mercury has very little to offer. Its outer electrons are a filled 6s pair, sitting on top of a filled 5d subshell. Both are complete, stable arrangements, so mercury atoms hold on to their electrons and behave a little like the atoms of a noble gas."),
            h2("Relativity tips the balance"),
            p("Filled subshells are only part of the explanation, since zinc and cadmium have the same arrangement and are solid. What sets mercury apart is its heavy nucleus. With 80 protons pulling on them, its inner electrons move at a large fraction of the speed of light, and relativistic effects shrink the 6s orbital and bind that pair even more tightly."),
            p("In 2013, a team led by Peter Schwerdtfeger tested this with computer simulations of melting mercury, run with and without relativity. Switching relativity on lowered the melting point by about 105 °C. Without it, mercury would be a solid on a normal day."),
            h2("What that means in practice"),
            p("Mercury's weak bonding explains more than its melting point. It also has a relatively low boiling point for a metal, at 357 °C, and it gives off vapour even at room temperature. That vapour is toxic, which is why mercury thermometers have largely been replaced."),
            p("It isn't entirely alone, either. Gallium melts at about 30 °C, so it will turn liquid in your hand, and caesium melts at about 28 °C. Mercury is still the only metal that stays liquid on an ordinary day."),
        ],
    },
    {
        "title": "How Mendeleev predicted elements nobody had found",
        "slug": "how-mendeleev-predicted-elements",
        "excerpt": "When Dmitri Mendeleev published his periodic table, he left gaps in it and described the missing elements in detail. Then chemists started finding them.",
        "blocks": [
            p("Several chemists in the 1860s noticed patterns among the known elements. What set Dmitri Mendeleev apart was the risk he took. When the pattern called for an element nobody knew about, he left a gap in his table, and then described what would eventually fill it."),
            h2("Trusting the pattern"),
            p("Mendeleev published his periodic table in 1869, arranging the 63 known elements mostly by atomic mass and grouping those with similar chemistry. Where no known element fit, he refused to force one in."),
            p("In 1871 he went further and predicted the properties of three missing elements, based on their neighbours in the table. He called them eka-aluminium, eka-boron and eka-silicon, using the Sanskrit word for \"one\" to mean one place beyond."),
            h2("The predictions come true"),
            ul(
                "<strong>Gallium (1875):</strong> found by Paul-Émile Lecoq de Boisbaudran in zinc ore. It matched eka-aluminium.",
                "<strong>Scandium (1879):</strong> found by Lars Fredrik Nilson in Uppsala. His colleague Per Teodor Cleve recognised it as eka-boron.",
                "<strong>Germanium (1886):</strong> found by Clemens Winkler. It matched eka-silicon closely, as the table below shows.",
            ),
            table(
                ["Property", "Predicted for eka-silicon", "Measured for germanium"],
                ["Atomic mass", "72", "72.6"],
                ["Density", "5.5 g/cm³", "5.3 g/cm³"],
                ["Oxide", "EsO₂", "GeO₂"],
                ["Chloride", "EsCl₄, boils below 100 °C", "GeCl₄, boils at 87 °C"],
            ),
            p("Gallium produced the best story. Lecoq de Boisbaudran measured its density at 4.7 g/cm³, and Mendeleev, who had never seen a sample, wrote to say it should be close to 6. After purifying his sample and measuring again, Lecoq de Boisbaudran got 5.9."),
            h2("Where he was wrong"),
            p("Not everything worked out. Mendeleev swapped tellurium and iodine, against their atomic masses, to keep their chemical families together, and could not explain why that was necessary. He also had no place for the noble gases, which were unknown at the time, and he speculated about elements lighter than hydrogen that don't exist."),
            h2("The missing explanation"),
            p("The answer to the tellurium problem came in 1913, when Henry Moseley used X-rays to show that each element has a whole number that rises one step at a time: its atomic number, the count of protons in its nucleus. Ordered by that number, tellurium and iodine fall into place with no need for a swap."),
            p("Moseley's work also showed exactly which gaps remained. One of them, the eka-manganese Mendeleev had also anticipated, was filled in 1937 by technetium, the first element made artificially. His table outlived every assumption he built it on, because the patterns in it were real."),
        ],
    },
    {
        "title": "The element found on the Sun before the Earth",
        "slug": "helium-found-on-the-sun-first",
        "excerpt": "Helium is the only element discovered in space before anyone found it on Earth. It took 27 years, and a uranium mineral, to bring it down to the ground.",
        "blocks": [
            p("Every other element was discovered here on Earth, often in a rock, a gas or a laboratory flask. Helium is the exception. It was first spotted in the light of the Sun, 150 million kilometres away, and for decades many chemists doubted it existed at all."),
            h2("A yellow line in the sunlight"),
            p("During a solar eclipse in August 1868, the French astronomer Pierre Janssen pointed a spectroscope at the Sun from India. A spectroscope splits light into its colours, and each element gives off its own set of sharp lines, like a fingerprint."),
            p("That year, Janssen and the English astronomer Norman Lockyer both worked out how to observe the Sun's outer layers without waiting for an eclipse. Lockyer noticed a bright yellow line at a wavelength of about 587 nanometres. It sat close to the well-known yellow lines of sodium, but it didn't match them, or any other known element."),
            h2("A name with a mistake in it"),
            p("Lockyer concluded that the line came from an element unknown on Earth, and named it with the chemist Edward Frankland after <em>helios</em>, the Greek word for the Sun. The ending <em>-ium</em> shows what they assumed: that it was a metal, like sodium or lithium. It is actually a noble gas, but the name stuck."),
            p("Many chemists were sceptical. An element that could only be seen in the sky was hard to accept, and a substance known only as one line in a spectrum could have been many things."),
            h2("Found in a uranium mineral"),
            p("The answer came in 1895. William Ramsay, who had recently helped to discover argon, treated a uranium mineral called cleveite with acid, hoping to find more argon in the gas it released. Instead he saw a bright yellow line, and he sent a sample to Lockyer and to William Crookes, who confirmed it was the line from the Sun."),
            p("In the same year, Per Teodor Cleve and Nils Abraham Langlet in Uppsala found helium in cleveite too, and were the first to measure its atomic mass with reasonable accuracy. The mineral itself had been named after Cleve."),
            h2("Why it was in the rock"),
            p("Finding helium in a uranium mineral was no coincidence, though nobody could explain it in 1895. When uranium and thorium decay, they emit alpha particles, and an alpha particle is a helium nucleus. Nearly all the helium on Earth was made this way, deep underground over billions of years, and some stays trapped in the same rock formations as natural gas."),
            p("That is how it was found in quantity. In 1903, a new gas well in Dexter, Kansas produced gas that wouldn't burn. Two years later, chemists at the University of Kansas found that it contained about 2% helium."),
            h2("Common in space, rare on Earth"),
            p("Helium makes up about a quarter of the ordinary matter in the universe by mass, but it is scarce on Earth. It is so light that once it reaches the atmosphere it can escape into space, and it forms almost no compounds that could hold it in place. The helium we use in MRI scanners and balloons is a resource that took billions of years to build up, and it doesn't come back."),
        ],
    },
]


def cdata(text):
    assert "]]>" not in text
    return f"<![CDATA[{text}]]>"


def item(article, post_id):
    content = "\n\n".join(article["blocks"])
    slug = article["slug"]
    return f"""	<item>
		<title>{escape(article["title"])}</title>
		<link>{SITE}/?p={post_id}</link>
		<pubDate>Mon, 02 Nov 2026 09:00:00 +0000</pubDate>
		<dc:creator>{cdata(AUTHOR_LOGIN)}</dc:creator>
		<guid isPermaLink="false">{SITE}/?p={post_id}</guid>
		<description></description>
		<content:encoded>{cdata(content)}</content:encoded>
		<excerpt:encoded>{cdata(article["excerpt"])}</excerpt:encoded>
		<wp:post_id>{post_id}</wp:post_id>
		<wp:post_date>{cdata(CREATED)}</wp:post_date>
		<wp:post_date_gmt>{cdata("0000-00-00 00:00:00")}</wp:post_date_gmt>
		<wp:post_modified>{cdata(CREATED)}</wp:post_modified>
		<wp:post_modified_gmt>{cdata("0000-00-00 00:00:00")}</wp:post_modified_gmt>
		<wp:comment_status>{cdata("closed")}</wp:comment_status>
		<wp:ping_status>{cdata("closed")}</wp:ping_status>
		<wp:post_name>{cdata(slug)}</wp:post_name>
		<wp:status>{cdata("draft")}</wp:status>
		<wp:post_parent>0</wp:post_parent>
		<wp:menu_order>0</wp:menu_order>
		<wp:post_type>{cdata("post")}</wp:post_type>
		<wp:post_password>{cdata("")}</wp:post_password>
		<wp:is_sticky>0</wp:is_sticky>
		<category domain="category" nicename="atomic">{cdata("Atomic")}</category>
		<category domain="post_tag" nicename="article">{cdata("article")}</category>
	</item>"""


def main():
    items = "\n".join(item(article, FIRST_POST_ID + i) for i, article in enumerate(ARTICLES))
    document = f"""<?xml version="1.0" encoding="UTF-8" ?>
<rss version="2.0"
	xmlns:excerpt="http://wordpress.org/export/1.2/excerpt/"
	xmlns:content="http://purl.org/rss/1.0/modules/content/"
	xmlns:wfw="http://wellformedweb.org/CommentAPI/"
	xmlns:dc="http://purl.org/dc/elements/1.1/"
	xmlns:wp="http://wordpress.org/export/1.2/">
<channel>
	<title>Atomic articles</title>
	<link>{SITE}</link>
	<description>Articles for the Learn tab of Atomic</description>
	<language>en-US</language>
	<wp:wxr_version>1.2</wp:wxr_version>
	<wp:base_site_url>https://jlindemann.se/homepage</wp:base_site_url>
	<wp:base_blog_url>{SITE}</wp:base_blog_url>
	<wp:author>
		<wp:author_login>{cdata(AUTHOR_LOGIN)}</wp:author_login>
		<wp:author_display_name>{cdata(AUTHOR_NAME)}</wp:author_display_name>
	</wp:author>
{items}
</channel>
</rss>
"""
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "atomic-articles.xml")
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(document)
    print("wrote", path, len(ARTICLES), "articles")


if __name__ == "__main__":
    main()
